package com.avy.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.Manifest
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.RecognitionListener
import android.os.Handler
import android.os.Looper
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Locale
import android.os.Bundle
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.*
import android.text.TextUtils
import java.net.URI

/** Google-style, native VICKY search results page. */
class AvySearchResultsActivity : Activity() {
    private val bg = Color.rgb(3, 10, 20)
    private val panel = Color.rgb(7, 25, 42)
    private val cyan = Color.rgb(0, 196, 255)
    private val muted = Color.rgb(153, 184, 205)
    private lateinit var root: LinearLayout
    private lateinit var searchInput: EditText
    private lateinit var resultsBox: LinearLayout
    private lateinit var metaText: TextView
    private var allResults: List<AvySearchEngine.Result> = emptyList()
    private var currentAnswer: AvySearchEngine.QuickAnswer? = null
    private var activeTab = "सभी"
    private var currentQuery = ""
    // Each search owns a monotonically increasing request id. Late responses
    // from older requests must never overwrite the latest query's UI.
    private var activeSearchId = 0L
    private var voiceRecognizer: SpeechRecognizer? = null
    private var backgroundMicYielded = false
    private var voiceStartRequestId = 0
    private val voicePermissionRequest = 6201

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        currentQuery = intent.getStringExtra(EXTRA_QUERY).orEmpty()
        buildUi()
        window?.setLayout((resources.displayMetrics.widthPixels * 0.96f).toInt(), (resources.displayMetrics.heightPixels * 0.88f).toInt())
        window?.setBackgroundDrawableResource(android.R.color.transparent)
        window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        runSearch(currentQuery)
    }

    private fun buildUi() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(bg); setPadding(dp(16), dp(12), dp(16), dp(12)) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; orientation = LinearLayout.HORIZONTAL }
        header.addView(TextView(this).apply { text = "VICKY"; textSize = 27f; setTextColor(cyan); typeface = Typeface.DEFAULT_BOLD })
        header.addView(TextView(this).apply { text = "  Search"; textSize = 17f; setTextColor(Color.WHITE) })
        root.addView(header)

        val searchRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = rounded(panel, cyan, 28); setPadding(dp(12), dp(4), dp(6), dp(4)) }
        searchInput = EditText(this).apply {
            setSingleLine(true); textSize = 16f; setTextColor(Color.WHITE); setHintTextColor(muted); hint = "वेब पर खोजें"; setBackgroundColor(Color.TRANSPARENT)
            imeOptions = EditorInfo.IME_ACTION_SEARCH; setText(currentQuery)
            setOnEditorActionListener { _, action, _ -> if (action == EditorInfo.IME_ACTION_SEARCH) { runSearch(text.toString()); true } else false }
        }
        searchRow.addView(searchInput, LinearLayout.LayoutParams(0, dp(48), 1f))
        val go = TextView(this).apply { text = "⌕"; textSize = 27f; gravity = Gravity.CENTER; setTextColor(cyan); setPadding(dp(12), 0, dp(12), 0); setOnClickListener { runSearch(searchInput.text.toString()) } }
        searchRow.addView(go)
        val mic = TextView(this).apply {
            text = "🎙"; textSize = 20f; gravity = Gravity.CENTER; setTextColor(cyan)
            setPadding(dp(8), 0, dp(8), 0); contentDescription = "आवाज़ से खोजें"
            setOnClickListener { startVoiceSearch() }
        }
        searchRow.addView(mic)
        root.addView(searchRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(14) })

        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        listOf("सभी", "समाचार", "विकिपीडिया", "वेब").forEach { label ->
            val tab = TextView(this).apply { text = label; textSize = 14f; setPadding(dp(10), dp(14), dp(10), dp(12)); setTextColor(if (label == activeTab) cyan else muted); setOnClickListener { activeTab = label; refreshResults() } }
            tabs.addView(tab, LinearLayout.LayoutParams(0, -2, 1f))
        }
        root.addView(tabs)
        val divider = android.view.View(this).apply { setBackgroundColor(Color.rgb(28, 58, 78)) }
        root.addView(divider, LinearLayout.LayoutParams(-1, dp(1)))
        metaText = TextView(this).apply { textSize = 12f; setTextColor(muted); setPadding(dp(2), dp(10), dp(2), dp(8)) }
        root.addView(metaText)
        val scroll = ScrollView(this).apply { isFillViewport = true }
        resultsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(resultsBox)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun runSearch(query: String) {
        currentQuery = query.trim()
        if (currentQuery.isBlank()) { Toast.makeText(this, "क्या खोजना है, लिखें", Toast.LENGTH_SHORT).show(); return }
        val requestId = ++activeSearchId
        searchInput.setText(currentQuery)
        metaText.text = "खोज रहे हैं…"
        allResults = emptyList()
        currentAnswer = null
        resultsBox.removeAllViews()
        AvySearchEngine.search(this, currentQuery) { response -> runOnUiThread {
            if (isFinishing || isDestroyed || requestId != activeSearchId) return@runOnUiThread
            allResults = response.results
            currentAnswer = response.answer
            val providerLabel = response.providers.joinToString().ifBlank { "कोई स्रोत जवाब नहीं दे पाया" }
            metaText.text = "${allResults.size} परिणाम  •  ${response.elapsedMs} ms  •  $providerLabel"
            refreshResults()
        } }
    }

    private fun refreshResults() {
        resultsBox.removeAllViews()
        val shown = when (activeTab) {
            "समाचार" -> allResults.filter { it.source.contains("News", true) }
            "विकिपीडिया" -> allResults.filter { it.source.contains("Wikipedia", true) }
            "वेब" -> allResults.filter { !it.source.contains("Wikipedia", true) && !it.source.contains("News", true) }
            else -> allResults
        }
        if (activeTab == "सभी") {
            currentAnswer?.let { answer ->
                val answerCard = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = rounded(Color.rgb(8, 34, 53), cyan, 16)
                    setPadding(dp(14), dp(12), dp(14), dp(13))
                }
                answerCard.addView(TextView(this).apply {
                    text = "✦  सीधा जवाब"
                    textSize = 15f
                    setTextColor(cyan)
                    typeface = Typeface.DEFAULT_BOLD
                })
                answerCard.addView(TextView(this).apply {
                    text = answer.text
                    textSize = 16f
                    setTextColor(Color.WHITE)
                    setPadding(0, dp(9), 0, dp(8))
                })
                answerCard.addView(TextView(this).apply {
                    text = "स्रोत: ${answer.source}  •  पूरा स्रोत खोलें"
                    textSize = 12f
                    setTextColor(Color.rgb(91, 207, 157))
                    setOnClickListener { openResult(answer.url) }
                })
                resultsBox.addView(answerCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
            }
        }
        if (shown.isEmpty()) {
            resultsBox.addView(TextView(this).apply { text = if (allResults.isEmpty()) "कोई परिणाम नहीं मिला। दूसरा सवाल या अलग शब्द आज़माएँ।" else "इस टैब में परिणाम नहीं हैं।"; textSize = 15f; setTextColor(muted); setPadding(dp(8), dp(24), dp(8), dp(24)) })
            return
        }
        shown.forEach { result ->
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = rounded(panel, Color.rgb(16, 55, 78), 16); setPadding(dp(14), dp(12), dp(14), dp(13)); isClickable = true; setOnClickListener { openResult(result.url) } }
            val sourceRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val host = try { URI(result.url).host?.removePrefix("www.") ?: result.source } catch (_: Exception) { result.source }
            val iconColor = when (result.source) { "Wikipedia" -> Color.rgb(115, 125, 145); "Google News" -> Color.rgb(66, 133, 244); else -> Color.rgb(0, 150, 136) }
            val favicon = TextView(this).apply { text = host.take(1).uppercase(); textSize = 13f; gravity = Gravity.CENTER; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD; background = oval(iconColor); }
            sourceRow.addView(favicon, LinearLayout.LayoutParams(dp(26), dp(26)))
            val hostInfo = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(9), 0, 0, 0) }
            hostInfo.addView(TextView(this).apply { text = result.source; textSize = 13f; setTextColor(Color.WHITE) })
            hostInfo.addView(TextView(this).apply { text = host; textSize = 11f; setTextColor(muted); maxLines = 1; ellipsize = TextUtils.TruncateAt.END })
            sourceRow.addView(hostInfo, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(sourceRow)
            card.addView(TextView(this).apply { text = result.title; textSize = 18f; setTextColor(Color.rgb(105, 190, 255)); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); setPadding(0, dp(10), 0, dp(5)); maxLines = 3 })
            if (result.snippet.isNotBlank()) card.addView(TextView(this).apply { text = result.snippet; textSize = 14f; setTextColor(Color.rgb(216, 229, 238)); maxLines = 4; ellipsize = TextUtils.TruncateAt.END })
            card.addView(TextView(this).apply { text = host; textSize = 12f; setTextColor(Color.rgb(91, 207, 157)); setPadding(0, dp(8), 0, 0); maxLines = 1 })
            resultsBox.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        }
    }

    private fun startVoiceSearch() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), voicePermissionRequest)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            Toast.makeText(this, "फोन पर Voice Recognition उपलब्ध नहीं है।", Toast.LENGTH_LONG).show()
            return
        }

        // If background listening is running, explicitly yield its microphone before
        // creating the Search recognizer. Resume it on every completion/error path.
        voiceStartRequestId++
        val requestId = voiceStartRequestId
        destroyVoiceRecognizer()
        AvyListeningService.pauseForForegroundMic()
        backgroundMicYielded = true
        metaText.text = "माइक्रोफोन तैयार हो रहा है…"
        Handler(Looper.getMainLooper()).postDelayed({
            if (isFinishing || isDestroyed || requestId != voiceStartRequestId) {
                resumeBackgroundMicIfNeeded()
                return@postDelayed
            }
            try {
                val route = AvyAudioDeviceManager.beginSpeechCapture(this)
                metaText.text = "माइक्रोफोन: $route"
                val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
                voiceRecognizer = recognizer
                recognizer.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) { metaText.text = "बोलिए, VICKY सुन रहा है…" }
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() { metaText.text = "आवाज़ समझ रहा है…" }
                    override fun onError(error: Int) {
                        destroyVoiceRecognizer()
                        metaText.text = "Voice Search नहीं हो पाया। दोबारा कोशिश करें। (त्रुटि $error)"
                        resumeBackgroundMicIfNeeded()
                    }
                    override fun onResults(results: Bundle?) {
                        val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                        destroyVoiceRecognizer()
                        resumeBackgroundMicIfNeeded()
                        if (spoken.isNotBlank()) { searchInput.setText(spoken); runSearch(spoken) }
                        else metaText.text = "आवाज़ समझ नहीं आई। दोबारा कोशिश करें।"
                    }
                    override fun onPartialResults(partialResults: Bundle?) {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, getSharedPreferences("avy_settings", MODE_PRIVATE).getString("speech_locale", "hi-IN") ?: "hi-IN")
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "VICKY Search के लिए बोलें")
                }
                recognizer.startListening(intent)
            } catch (e: Exception) {
                destroyVoiceRecognizer()
                metaText.text = "माइक शुरू नहीं हुआ: ${e.localizedMessage ?: "त्रुटि"}"
                resumeBackgroundMicIfNeeded()
            }
        }, 450)
    }

    private fun destroyVoiceRecognizer() {
        AvyAudioDeviceManager.endSpeechCapture(this)
        val current = voiceRecognizer
        voiceRecognizer = null
        try { current?.cancel() } catch (_: Exception) {}
        try { current?.destroy() } catch (_: Exception) {}
    }

    private fun resumeBackgroundMicIfNeeded() {
        if (!backgroundMicYielded) return
        backgroundMicYielded = false
        AvyListeningService.resumeBackgroundMic()
    }

    override fun onDestroy() {
        voiceStartRequestId++
        destroyVoiceRecognizer()
        resumeBackgroundMicIfNeeded()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == voicePermissionRequest && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startVoiceSearch()
        else if (requestCode == voicePermissionRequest) Toast.makeText(this, "Voice Search के लिए माइक्रोफोन अनुमति जरूरी है।", Toast.LENGTH_LONG).show()
    }


    private fun openResult(url: String) { try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } catch (_: Exception) { Toast.makeText(this, "लिंक नहीं खुल पाया", Toast.LENGTH_SHORT).show() } }
    private fun rounded(color: Int, stroke: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat(); setStroke(dp(1), stroke) }
    private fun oval(color: Int) = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(color) }
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object { const val EXTRA_QUERY = "avy_search_query" }
}
