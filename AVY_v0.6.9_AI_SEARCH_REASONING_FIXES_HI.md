# AVY v0.6.9 – AI Search & Reasoning Fixes

## इस revision में
- Devanagari nukta को whitespace में बदलने की गलती हटाई; Unicode NFC normalization सुरक्षित रखी।
- Wikipedia Direct Answer अब arbitrary first-paragraph sentence को fallback answer नहीं बनाता। विषय का title match, query coverage और प्रश्न-प्रकार के अनुरूप sentence evidence आवश्यक है।
- Capital, location और person intent के लिए अधिक सख्त sentence checks जोड़े। पर्याप्त प्रमाण न मिलने पर Direct Answer खाली रहेगा; सामान्य search results फिर भी दिखेंगे।
- Gemini callback text के लिए AtomicReference उपयोग किया और synthesis wait को 6.5 सेकंड तक सीमित किया।
- Gemini Interactions response parser में `outputs` text shape जोड़ा; tool/non-text content को answer में नहीं जोड़ा जाता।
- API error detail सीमित की; versionName 0.6.9 / versionCode 25।

## सत्यापन सीमा
इस source revision पर ZIP integrity और static source checks किए जा सकते हैं। Android build/runtime test तभी प्रमाणित होगा जब Gradle distribution, Android SDK और आवश्यक dependencies उपलब्ध हों। Gemini model/API की वास्तविक उपलब्धता वैध API key और live device/network test के बिना प्रमाणित नहीं है।
