# AVY v0.6.5 – Search Relevance + Evidence-Based Direct Answer

## क्या बदला
- Search query cleanup अब सवाल के intent शब्द (कौन/कहाँ/कब/क्यों/कैसे) नहीं हटाता; केवल conversational filler हटाता है।
- Result ranking में title relevance को अधिक weight दिया गया है और केवल generic snippet-word matches वाले pages reject किए जाते हैं।
- Search results मिलने पर, यदि user ने Gemini API key configure की है, AVY उपलब्ध source titles/snippets के आधार पर छोटा direct answer बनाने की कोशिश करता है। Prompt में unsupported facts न जोड़ने और evidence कम होने पर साफ बताने के निर्देश हैं।
- Gemini unavailable, API key missing, timeout या service error पर sourced provider answer fallback रहता है; कोई fake answer नहीं दिखाया जाता।
- Google-style result cards, tabs और voice-search UI को नहीं बदला गया।
- Version bumped to 0.6.5 / versionCode 21.

## जरूरी सीमाएँ
- यह बदलाव source-level implementation है; इस environment में Gradle distribution download network DNS failure के कारण APK build नहीं हो पाया।
- इसलिए Android compile, installation और real-device search quality अभी verify नहीं हुई है।
- AI-generated direct answer के लिए AVY Settings में Gemini API key configured होना जरूरी है। बिना key के AVY केवल उपलब्ध search-provider extracts पर निर्भर करेगा।
- Search providers की coverage/accuracy और network availability पर परिणाम निर्भर रहेंगे; यह ChatGPT/GPT-6 के समान मॉडल होने का दावा नहीं है।
