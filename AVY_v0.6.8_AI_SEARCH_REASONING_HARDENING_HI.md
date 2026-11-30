# AVY v0.6.8 – AI Search & Reasoning hardening

## v0.6.7 audit के बाद किए गए वास्तविक source बदलाव

1. **Wikipedia Direct Answer sentence gate:** सवाल के intent शब्द मौजूद होने भर से कोई भी पहला वाक्य स्वीकार नहीं होगा। चुने गए वाक्य में meaningful query term का मिलना आवश्यक है; capital प्रश्न के लिए capital/राजधानी वाला वाक्य प्राथमिक रहेगा।
2. **Gemini failure isolation:** API Key, HTTP/API, quota, connection और empty-response संदेशों को synthesized factual answer मानकर नहीं दिखाया जाएगा; उपलब्ध sourced fallback इस्तेमाल होगा।
3. **Gemini response parsing:** Interactions API के `model_output` steps में text parts पढ़े जाते हैं; वैकल्पिक `output_text`, `output[]` text और legacy candidates shapes भी संभाले जाते हैं। Tool-call/non-text parts को answer text नहीं माना जाता।
4. **Latest-search-wins UI:** हर खोज को request ID मिलता है। पहले query का देर से आया callback नई query के परिणाम/Direct Answer को overwrite नहीं कर सकता। नई खोज शुरू होते ही पुराने cards और answer साफ होते हैं।
5. **Unicode normalization:** Query और relevance tokens पर Unicode NFC normalization तथा nukta normalization लागू।
6. **Version/CI consistency:** Version 0.6.8 / versionCode 24; About label और GitHub Actions workflow validation/artifact नाम अपडेट। पिछला workflow v0.6.0/versionCode 16 की जाँच कर रहा था, इसलिए नए source पर CI preflight fail होता।

## जाँच का परिणाम

- ZIP integrity: पास (`unzip -t`).
- Static source assertions: पास (version consistency, stale `questionIntent` bypass हटना, latest-search request guard, Gemini error fallback markers, CI validation values).
- Android Gradle build: इस environment में नहीं चला; Gradle 8.9 distribution download `services.gradle.org` DNS `UnknownHostException` से विफल हुआ। इसे compile pass नहीं कहा जा सकता।
- Device/network runtime tests: अभी आवश्यक हैं; इस package को device-tested या production-perfect नहीं कहा जा रहा।

## शेष सीमाएँ

- Search ranking अभी lexical/IDF आधारित है, embeddings या full semantic retrieval नहीं।
- AI synthesis Gemini API key, model availability, quota और network पर निर्भर है।
- Android device पर Hindi/English mixed queries, news freshness, API response shapes और low-network fallback का परीक्षण आवश्यक है।
