# AVY v0.6.7 – AI Search & Reasoning सुधार

## इस संस्करण में
1. Search cache अब केवल fresh search विफल होने पर fallback रहता है।
2. Direct Answer के लिए wait window बढ़ाई गई है ताकि धीमे provider response को समय मिले।
3. DuckDuckGo Instant Answer में meaningful-token overlap और multi-term coverage validation जोड़ी गई है।
4. Wikipedia Direct Answer से generic “है/is/was” cue हटाए गए; सवाल के intent के अनुसार सीमित cue और query coverage लागू हैं।
5. Search ranking को title/snippet field weights, inverse document frequency (IDF), query coverage और phrase bonus वाले lightweight BM25-inspired scorer से बदला गया है।
6. Hindi/English stop words और Unicode tokenization को एक साझा helper में रखा गया है।
7. Version: 0.6.7 / versionCode 23.

## ईमानदार सीमाएँ
- यह semantic embedding या ChatGPT-जैसा trained reasoning model नहीं है; यह बेहतर lexical retrieval और evidence gating है।
- AI synthesis अभी configured GeminiBrain पर निर्भर है। बिना AI key के केवल sourced provider answer उपलब्ध हो सकता है।
- Network calls live internet पर निर्भर हैं।
- इस environment में Android SDK/Gradle distribution उपलब्ध न होने के कारण APK compilation और device runtime test प्रमाणित नहीं किए गए।

## अगली अनिवार्य जाँच
Windows पर Gradle build, फिर निम्न test queries: “भारत की राजधानी क्या है?”, “ताजमहल कहाँ है?”, “Who is the President of India?”, “Motorola Edge 60 Fusion की विशेषताएँ क्या हैं?”, “आज भारत की प्रमुख खबरें क्या हैं?”। गलत या unsupported direct answer को pass नहीं माना जाए।
