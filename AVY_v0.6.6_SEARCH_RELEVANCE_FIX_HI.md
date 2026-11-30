# AVY v0.6.6 – Search relevance fixes

इस अपडेट में v0.6.5 के Search Engine पर केंद्रित सुधार किए गए हैं:

1. **Fresh search first:** 10 मिनट का cache अब नए network search को रोकता नहीं है। Cache केवल तब fallback है जब fresh providers से usable results न मिलें।
2. **Better ranking:** title और snippet दोनों में meaningful query terms का overlap मापा जाता है। केवल एक generic शब्द मिलने पर result को प्राथमिकता नहीं मिलती; snippet-only matches भी उचित relevance होने पर स्वीकार किए जाते हैं।
3. **Safer instant answer:** DuckDuckGo Instant Answer को तभी स्वीकार किया जाता है जब उसके heading/answer में query के meaningful terms का पर्याप्त overlap हो।
4. **Better Wikipedia answer cues:** सामान्य शब्द “है/is” को answer evidence नहीं माना जाता; सवाल के प्रकार के अनुसार cue words देखे जाते हैं।
5. **Honest AI attribution:** कई search results से synthesized जवाब को “कई वेब स्रोतों का सार” कहा जाता है, न कि केवल पहले स्रोत का उत्तर। नीचे दिया लिंक एक संदर्भ स्रोत है।
6. Version bumped to **0.6.6 / versionCode 22**.

## सीमाएँ और टेस्ट स्थिति

- यह deterministic keyword-based relevance सुधार है; semantic search या ChatGPT-जैसी पूर्ण समझ का दावा नहीं है।
- AI-generated direct answer अभी भी configured Gemini brain पर निर्भर है; Gemini unavailable होने पर sourced provider answer या कोई direct answer न दिखना संभव है।
- इस environment में Android SDK/Gradle distribution उपलब्ध नहीं होने के कारण APK build और phone runtime test सत्यापित नहीं हुए। ZIP/source static checks किए जा सकते हैं, लेकिन final APK verification के लिए Windows/Android Studio build आवश्यक है।
