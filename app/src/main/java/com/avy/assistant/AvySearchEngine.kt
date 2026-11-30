package com.avy.assistant

import android.content.Context
import android.text.Html
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.CompletionService
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Provider-independent web search. Search works without Gemini or any generative model. */
object AvySearchEngine {
    data class Result(val title: String, val url: String, val snippet: String, val source: String)
    data class QuickAnswer(val text: String, val source: String, val url: String)
    data class SearchResponse(val query: String, val results: List<Result>, val elapsedMs: Long, val providers: List<String>, val errors: List<String>, val answer: QuickAnswer? = null)
    private data class ProviderResult(val name: String, val results: List<Result>)

    private const val PREFS = "avy_search_cache"
    private const val TTL_MS = 10 * 60 * 1000L
    private const val PROVIDER_TIMEOUT_MS = 6800L
    private const val TOTAL_TIMEOUT_MS = 7200L
    private val pool = Executors.newFixedThreadPool(4)

    fun search(context: Context, rawQuery: String, callback: (SearchResponse) -> Unit) {
        val query = rawQuery.trim().replace(Regex("\\s+"), " ").take(240)
        Thread {
            val started = System.currentTimeMillis()
            if (query.isBlank()) {
                callback(SearchResponse(query, emptyList(), 0, emptyList(), listOf("खोजने के लिए सवाल खाली है")))
                return@Thread
            }
            // Cache is a fallback, never a substitute for a fresh search. This prevents
            // an old result set from masking newer or more relevant provider results.
            val cachedResults = readCache(context, query)
            val providerQuery = prepareQuery(query)
            val answerFuture = pool.submit(Callable { smartDirectAnswer(query, providerQuery) })
            val newsIntent = isNewsQuery(query)
            val completion: CompletionService<ProviderResult> = ExecutorCompletionService(pool)
            val tasks = listOf(
                completion.submit(Callable { ProviderResult("DuckDuckGo", duckDuckGo(providerQuery)) }),
                completion.submit(Callable { ProviderResult("Wikipedia", wikipedia(providerQuery)) }),
                completion.submit(Callable { ProviderResult("Google News RSS", googleNews(providerQuery)) })
            )
            val results = mutableListOf<Result>()
            val providers = mutableListOf<String>()
            val errors = mutableListOf<String>()
            val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(TOTAL_TIMEOUT_MS)
            var received = 0
            while (received < tasks.size) {
                val remaining = deadline - System.nanoTime()
                if (remaining <= 0) break
                val future = try { completion.poll(remaining, TimeUnit.NANOSECONDS) } catch (_: InterruptedException) { Thread.currentThread().interrupt(); null } ?: break
                received++
                try {
                    val item = future.get()
                    val accepted = if (!newsIntent && item.name == "Google News RSS") emptyList() else item.results
                    if (accepted.isNotEmpty()) { results.addAll(accepted); providers.add(item.name) }
                    else if (item.name != "Google News RSS" || newsIntent) errors.add("${item.name}: कोई परिणाम नहीं")
                } catch (e: Exception) { errors.add("सर्च स्रोत त्रुटि: ${e.cause?.message ?: e.message ?: "network error"}") }
            }
            tasks.forEach { if (!it.isDone) it.cancel(true) }
            if (received < tasks.size) errors.add("कुछ स्रोत समय सीमा में जवाब नहीं दे पाए")
            val freshRanked = rankAndDeduplicate(results, query, newsIntent).take(15)
            val ranked = if (freshRanked.isNotEmpty()) freshRanked else cachedResults.orEmpty()
            if (freshRanked.isNotEmpty()) writeCache(context, query, freshRanked)
            else if (cachedResults != null) errors.add("नेटवर्क स्रोत उपलब्ध नहीं थे; हाल के सहेजे परिणाम दिखाए गए हैं")
            val sourceAnswer = try { answerFuture.get(6800, TimeUnit.MILLISECONDS) } catch (_: Exception) { answerFuture.cancel(true); null }
            val answer = buildEvidenceBasedAnswer(context, query, ranked, sourceAnswer)
            val usedProviders = if (freshRanked.isNotEmpty()) providers.distinct() else if (cachedResults != null) listOf("Local Cache") else providers.distinct()
            callback(SearchResponse(query, ranked, System.currentTimeMillis() - started, usedProviders, errors, answer))
        }.start()
    }

    /** Use the configured AI brain to synthesize a concise answer from retrieved sources.
     * If AI is unavailable or evidence is weak, retain the provider's sourced extract instead.
     */
    private fun buildEvidenceBasedAnswer(
        context: Context,
        query: String,
        results: List<Result>,
        fallback: QuickAnswer?
    ): QuickAnswer? {
        if (results.isEmpty() || !GeminiBrain.hasApiKey(context)) return fallback
        val evidence = results.take(6).joinToString("\n\n") { item ->
            "स्रोत: ${item.source}\nशीर्षक: ${item.title}\nविवरण: ${item.snippet.take(900)}\nURL: ${item.url}"
        }
        val prompt = """यूज़र का सवाल: $query

नीचे वेब सर्च से मिले स्रोत हैं। इनके आधार पर यूज़र को सीधे, स्पष्ट और स्वाभाविक हिंदी/यूज़र की भाषा में जवाब दो।
नियम:
1) पहले सवाल का सीधा उत्तर दो; अनावश्यक भूमिका मत लिखो।
2) केवल नीचे दिए स्रोतों से समर्थित तथ्य बताओ। अपनी जानकारी से खाली जगह मत भरो।
3) स्रोतों में पर्याप्त प्रमाण न हो या स्रोत आपस में टकराएँ तो साफ कहो कि उपलब्ध स्रोतों से पक्का उत्तर नहीं मिला।
4) जवाब छोटा रखो (2-5 वाक्य); तारीख/संख्या हो तो स्रोत के अनुसार सही रखो।
5) स्रोतों के URL या नकली उद्धरण मत बनाओ।

स्रोत:
$evidence"""
        val latch = java.util.concurrent.CountDownLatch(1)
        val aiText = java.util.concurrent.atomic.AtomicReference("")
        try {
            GeminiBrain.ask(context, prompt) { response ->
                aiText.set(response.trim())
                latch.countDown()
            }
            latch.await(6500, TimeUnit.MILLISECONDS)
        } catch (_: Exception) { }
        val failureMarkers = listOf(
            "API Key", "API में समस्या", "कनेक्शन त्रुटि", "उपयोग सीमा",
            "खाली जवाब", "Gemini से जवाब नहीं मिला", "HTTP 400", "HTTP 401",
            "HTTP 403", "HTTP 404", "HTTP 429"
        )
        val generatedText = aiText.get()
        val looksLikeFailure = generatedText.isBlank() || failureMarkers.any { generatedText.contains(it, ignoreCase = true) }
        if (looksLikeFailure) return fallback
        // Do not display short status/error-like responses as a synthesized factual answer.
        if (generatedText.length < 18 || generatedText.startsWith("Gemini", ignoreCase = true)) return fallback
        // The answer is synthesized from multiple results; label it honestly as a
        // multi-source summary. The URL remains a first reference link, not sole attribution.
        val source = results.first()
        return QuickAnswer(generatedText.take(1400), "कई वेब स्रोतों का सार", source.url)
    }

    private fun request(url: String, accept: String = "application/json,text/html,application/rss+xml,application/xml;q=0.9,*/*;q=0.8"): String {
        val c = (URL(url).openConnection() as HttpURLConnection)
        try {
            c.requestMethod = "GET"
            c.connectTimeout = 3500
            c.readTimeout = 4200
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36 VICKYAssistant/0.6")
            c.setRequestProperty("Accept", accept)
            val code = c.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            return c.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { c.disconnect() }
    }

    private fun decode(value: String): String {
        val noScripts = value.replace(Regex("(?is)<script[^>]*>.*?</script>|<style[^>]*>.*?</style>"), " ")
        val decoded = Html.fromHtml(noScripts, Html.FROM_HTML_MODE_LEGACY).toString()
        return decoded.replace(Regex("(?i)a\\s+href\\s*=\\s*['\\\"][^'\\\"]*['\\\"]"), " ")
            .replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
    }

    private fun prepareQuery(raw: String): String {
        val normalized = java.text.Normalizer.normalize(raw.trim(), java.text.Normalizer.Form.NFC)
            // Keep Devanagari nukta intact; replacing it with a space splits valid words.
            .replace(Regex("[؟?！!।,;]+"), " ")
            .replace(Regex("\\s+"), " ")
        // Remove only conversational wrappers. Keep intent words (कौन/कहाँ/कब/क्यों/कैसे)
        // because they help search providers understand what kind of answer is required.
        val filler = setOf("मुझे", "जरा", "प्लीज", "please", "बताओ", "बताइए", "समझाओ", "जानकारी", "देना", "करके", "देखो", "search", "सर्च")
        val words = normalized.split(" ").filter { it.isNotBlank() && it.lowercase(Locale.ROOT) !in filler }
        return words.joinToString(" ").ifBlank { normalized }.take(180)
    }

    private fun isNewsQuery(query: String): Boolean {
        val q = query.lowercase(Locale.ROOT)
        return listOf("आज", "ताजा", "ताज़ा", "खबर", "समाचार", "न्यूज", "news", "latest", "today", "breaking", "headlines").any { q.contains(it) }
    }

    /** DuckDuckGo Lite HTML is parsed defensively; provider failure never blocks other sources. */
    private fun duckDuckGo(query: String): List<Result> {
        val html = request("https://lite.duckduckgo.com/lite/?q=" + URLEncoder.encode(query, "UTF-8"), "text/html")
        val out = mutableListOf<Result>()
        val anchors = Regex("(?is)<a\\b([^>]*)>(.*?)</a>")
        for (m in anchors.findAll(html)) {
            val attrs = m.groupValues[1]
            if (!Regex("(?i)class\\s*=\\s*['\"][^'\"]*result-link").containsMatchIn(attrs)) continue
            val href = Regex("(?i)href\\s*=\\s*['\"]([^'\"]+)").find(attrs)?.groupValues?.get(1) ?: continue
            val title = decode(Regex("(?is)<[^>]+>").replace(m.groupValues[2], " ").ifBlank { m.groupValues[2] })
            val cleanUrl = decode(href).let { if (it.startsWith("//")) "https:$it" else it }
            if (title.isNotBlank() && (cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) && !cleanUrl.contains("duckduckgo.com/y.js")) {
                out.add(Result(title, cleanUrl, "वेब सर्च परिणाम", "DuckDuckGo"))
            }
            if (out.size >= 8) break
        }
        return out
    }

    /**
     * Smart direct-answer chain: first use DuckDuckGo's sourced instant answer,
     * then Wikipedia's own search/extract API. It only promotes an extract when
     * the page is relevant to the question and the extract contains a usable
     * answer cue; otherwise normal result cards remain visible.
     */
    private fun smartDirectAnswer(originalQuery: String, cleanedQuery: String): QuickAnswer? {
        instantAnswer(cleanedQuery)?.let { return it }
        return wikipediaDirectAnswer(originalQuery, cleanedQuery)
    }

    /** DuckDuckGo Instant Answer API: concise sourced answer, independent of Gemini. */
    private fun instantAnswer(query: String): QuickAnswer? {
        return try {
            val url = "https://api.duckduckgo.com/?q=${URLEncoder.encode(query, "UTF-8")}&format=json&no_html=1&skip_disambig=1"
            val json = JSONObject(request(url, "application/json"))
            val heading = json.optString("Heading").trim()
            val abstractText = json.optString("AbstractText").trim()
            val answerText = json.optString("Answer").trim()
            val definition = json.optString("Definition").trim()
            val text = when {
                answerText.isNotBlank() -> answerText
                abstractText.isNotBlank() -> abstractText
                definition.isNotBlank() -> definition
                else -> ""
            }
            val sourceUrl = json.optString("AbstractURL").ifBlank { json.optString("DefinitionURL") }
            if (text.isBlank() || sourceUrl.isBlank() || !sourceUrl.startsWith("http")) null
            else {
                val terms = meaningfulTokens(query)
                val evidenceText = meaningfulTokens("$heading $text").toSet()
                val hits = terms.count { term -> term in evidenceText || evidenceText.any { it.length >= 4 && (it.startsWith(term) || term.startsWith(it)) } }
                val coverage = if (terms.isEmpty()) 0.0 else hits.toDouble() / terms.size
                // Reject popular but unrelated instant answers; require stronger overlap
                // for multi-concept questions and never treat question words as evidence.
                if (terms.isEmpty() || hits < minOf(2, terms.size) || (terms.size >= 4 && coverage < 0.40)) null
                else QuickAnswer(text.take(900), heading.ifBlank { URI(sourceUrl).host?.removePrefix("www.") ?: "DuckDuckGo" }, sourceUrl)
            }
        } catch (_: Exception) { null }
    }

    private fun wikipediaDirectAnswer(originalQuery: String, query: String): QuickAnswer? {
        return try {
            val language = if (originalQuery.any { it in '\u0900'..'\u097F' }) "hi" else "en"
            val searchUrl = "https://${language}.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=" +
                URLEncoder.encode(query, "UTF-8") + "&gsrlimit=5&prop=extracts&exintro=1&explaintext=1&exchars=1600&format=json"
            val json = JSONObject(request(searchUrl))
            val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return null
            val terms = meaningfulTokens(query)
            if (terms.isEmpty()) return null

            val q = originalQuery.lowercase(Locale.ROOT)
            val asksCapital = q.contains("राजधानी") || q.contains("capital")
            val asksLocation = listOf("कहाँ", "कहां", "स्थित", "where", "located").any { q.contains(it) }
            val asksPerson = listOf("कौन", "who", "जन्म", "born").any { q.contains(it) }
            val candidates = mutableListOf<Pair<Double, QuickAnswer>>()
            val keys = pages.keys()
            while (keys.hasNext()) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val title = page.optString("title").trim()
                val extract = page.optString("extract").replace(Regex("\\s+"), " ").trim()
                val pageId = page.optLong("pageid", 0)
                if (title.isBlank() || extract.length < 60 || pageId <= 0) continue

                val titleTokens = meaningfulTokens(title).toSet()
                val extractTokens = meaningfulTokens(extract).toSet()
                val titleHits = terms.count { it in titleTokens }
                val extractHits = terms.count { it in extractTokens }
                val coverage = terms.count { it in titleTokens || it in extractTokens }.toDouble() / terms.size
                // A page must discuss the actual subject, not merely contain a generic intent word.
                if (titleHits == 0 || coverage < 0.50) continue

                val sentences = extract.split(Regex("(?<=[.!?।])\\s+"))
                    .map { it.trim() }.filter { it.length in 35..500 }
                val answerSentence = sentences.firstOrNull { sentence ->
                    val st = meaningfulTokens(sentence).toSet()
                    val subjectHits = terms.count { it in st }
                    val hasSubject = subjectHits >= if (terms.size == 1) 1 else 2
                    val lower = sentence.lowercase(Locale.ROOT)
                    val hasIntentEvidence = when {
                        asksCapital -> listOf("राजधानी", "capital").any { lower.contains(it) }
                        asksLocation -> listOf("स्थित", "located", "अवस्थित", "में स्थित", "situated", "based in").any { lower.contains(it) }
                        asksPerson -> listOf("जन्म", "born", "was an", "is a", "is an", "थे", "हैं").any { lower.contains(it) }
                        else -> true
                    }
                    hasSubject && hasIntentEvidence
                }
                // Do not promote an arbitrary first paragraph sentence when no answer evidence exists.
                if (answerSentence == null) continue
                val score = titleHits * 5.0 + extractHits * 1.5 + coverage * 4.0
                candidates.add(score to QuickAnswer(answerSentence.take(420), "Wikipedia", "https://${language}.wikipedia.org/?curid=$pageId"))
            }
            candidates.maxByOrNull { it.first }?.second
        } catch (_: Exception) { null }
    }

    private fun wikipedia(query: String): List<Result> {
        val language = if (query.any { it in '\u0900'..'\u097F' }) "hi" else "en"
        val base = "https://${language}.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch="
        val url = base + URLEncoder.encode(query, "UTF-8") + "&gsrlimit=8&prop=extracts&exintro=1&explaintext=1&exchars=500&format=json"
        val json = JSONObject(request(url))
        val pages = json.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val keys = pages.keys()
        val out = mutableListOf<Result>()
        while (keys.hasNext()) {
            val page = pages.optJSONObject(keys.next()) ?: continue
            val title = page.optString("title")
            val id = page.optLong("pageid", 0)
            if (title.isNotBlank() && id > 0) out.add(Result(title, "https://${language}.wikipedia.org/?curid=$id", page.optString("extract"), "Wikipedia"))
        }
        return out
    }

    /** Google News RSS adds a third, independent news-oriented source without an API key. */
    private fun googleNews(query: String): List<Result> {
        val hindi = query.any { it in '\u0900'..'\u097F' }
        val locale = if (hindi) "hi" else "en-IN"
        val country = if (hindi) "IN:hi" else "IN:en"
        val url = "https://news.google.com/rss/search?q=${URLEncoder.encode(query, "UTF-8")}&hl=$locale&gl=IN&ceid=$country"
        val xml = request(url, "application/rss+xml,application/xml,text/xml")
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(StringReader(xml))
        val out = mutableListOf<Result>()
        var event = parser.eventType
        var inItem = false
        var title = ""
        var link = ""
        var description = ""
        var current = ""
        while (event != XmlPullParser.END_DOCUMENT && out.size < 8) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    current = parser.name.lowercase(Locale.ROOT)
                    if (current == "item") { inItem = true; title = ""; link = ""; description = "" }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (inItem) when (current) {
                    "title" -> title += parser.text
                    "link" -> link += parser.text
                    "description" -> description += parser.text
                }
                XmlPullParser.END_TAG -> if (parser.name.equals("item", true) && inItem) {
                    val t = decode(title); val l = link.trim(); val s = decode(description)
                    if (t.isNotBlank() && l.startsWith("https://")) out.add(Result(t, l, s.take(500), "Google News"))
                    inItem = false
                }
            }
            event = parser.nextToken()
        }
        return out
    }

    /** Unicode-aware tokenization shared by relevance checks. */
    private fun meaningfulTokens(value: String): List<String> {
        val stop = setOf(
            "क्या", "है", "हैं", "था", "थी", "थे", "की", "का", "के", "को", "में", "पर", "से", "और", "या", "एक", "यह", "वह", "मुझे", "जरा", "बताओ", "बताइए", "कौन", "कब", "कहाँ", "क्यों", "कैसे", "कितना", "कितनी", "कितने", "please", "tell", "me", "about", "what", "who", "where", "when", "why", "how", "the", "is", "are", "was", "were", "of", "in", "on", "for", "to", "and", "a", "an"
        )
        return java.text.Normalizer.normalize(value.lowercase(Locale.ROOT), java.text.Normalizer.Form.NFC)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .map { it.trim() }.filter { it.length > 1 && it !in stop }.distinct()
    }

    /** Lightweight BM25-inspired ranking: field weights, query coverage, phrase and IDF. */
    private fun rankAndDeduplicate(items: List<Result>, query: String, newsIntent: Boolean): List<Result> {
        val terms = meaningfulTokens(query)
        if (terms.isEmpty()) return emptyList()
        val unique = items.distinctBy { it.url.substringBefore("?").trimEnd('/').lowercase(Locale.ROOT) }
        val docs = unique.map { item ->
            Triple(item, meaningfulTokens(item.title).toSet(), meaningfulTokens(item.snippet).toSet())
        }
        val docFrequency = terms.associateWith { term -> docs.count { (_, title, snippet) -> term in title || term in snippet } }
        return docs.mapNotNull { (item, titleTokens, snippetTokens) ->
            var score = 0.0
            var matched = 0
            terms.forEach { term ->
                val inTitle = term in titleTokens
                val inSnippet = term in snippetTokens
                if (inTitle || inSnippet) matched++
                val df = (docFrequency[term] ?: 0).coerceAtLeast(0)
                val idf = kotlin.math.ln(1.0 + (docs.size - df + 0.5) / (df + 0.5))
                if (inTitle) score += 3.2 * idf
                if (inSnippet && !inTitle) score += 1.15 * idf
            }
            val coverage = matched.toDouble() / terms.size
            val normalizedQuery = terms.joinToString(" ")
            val normalizedTitle = meaningfulTokens(item.title).joinToString(" ")
            if (normalizedTitle.contains(normalizedQuery) || item.title.contains(query.trim(), true)) score += 4.0
            if (item.source == "Google News" && newsIntent) score += 2.0
            if (item.source == "Wikipedia" && !newsIntent) score += 0.5
            // Avoid one-word accidental matches for multi-concept queries.
            val minMatched = when { terms.size == 1 -> 1; terms.size <= 3 -> 2; else -> 2 }
            if (matched < minMatched || (terms.size >= 4 && coverage < 0.30)) null
            else item to (score + coverage * 3.0)
        }.sortedByDescending { it.second }.map { it.first }
    }

    private fun cacheKey(query: String): String = MessageDigest.getInstance("SHA-256").digest(query.lowercase(Locale.ROOT).toByteArray()).joinToString("") { "%02x".format(it) }
    private fun readCache(context: Context, query: String): List<Result>? = try {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE); val key = cacheKey(query)
        val time = p.getLong("t_$key", 0L)
        if (System.currentTimeMillis() - time !in 0..TTL_MS) null else p.getString("q_$key", null)?.let { raw ->
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { Result(it.optString("title"), it.optString("url"), it.optString("snippet"), it.optString("source")) } }
        }
    } catch (_: Exception) { null }

    private fun writeCache(context: Context, query: String, items: List<Result>) {
        val arr = org.json.JSONArray()
        items.forEach { arr.put(JSONObject().put("title", it.title).put("url", it.url).put("snippet", it.snippet).put("source", it.source)) }
        val key = cacheKey(query)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("q_$key", arr.toString()).putLong("t_$key", System.currentTimeMillis()).apply()
    }
}
