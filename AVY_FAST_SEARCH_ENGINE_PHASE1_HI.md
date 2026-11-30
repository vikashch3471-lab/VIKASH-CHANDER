# AVY v0.6.1 — Fast Search Engine + Google-style Results UI

## Gemini से स्वतंत्र खोज
यह मॉड्यूल Gemini या किसी generative AI API को कॉल नहीं करता। Search results सीधे providers से आते हैं।

## Providers
1. DuckDuckGo Lite — सामान्य वेब परिणाम। HTML parsing defensive है; provider HTML बदलने पर यह provider fail हो सकता है, बाकी चलते रहेंगे।
2. Wikipedia API — देवनागरी query पर Hindi Wikipedia, अन्य query पर English Wikipedia।
3. Google News RSS — समाचार-केंद्रित तीसरा स्रोत; API key की जरूरत नहीं।

## Speed और resilience
- तीनों providers parallel में चलते हैं।
- प्रति HTTP request 3.5 सेकंड connect और 4.2 सेकंड read timeout।
- कुल provider collection deadline लगभग 5.7 सेकंड; समय सीमा के बाद बाकी काम cancel।
- एक provider विफल हो तो दूसरे providers के परिणाम दिखते हैं।
- SHA-256 query key के साथ 10 मिनट का local cache।
- duplicate URL हटाना और query-term ranking।
- अधिकतम 15 परिणाम।

## UI — AVY Google-style Results
Home screen के AVY Fast Search card और Voice Search दोनों से अलग पूर्ण Search Results Page खुलता है। इसमें Search Box, All / News / Wikipedia / Web tabs, स्रोत का रंगीन favicon-जैसा चिह्न, साफ domain, नीला clickable title, विवरण और हरा URL दिखता है। परिणाम कार्ड पर टैप करने से संबंधित वेबसाइट browser में खुलती है। यह native Android UI है; किसी वेब पेज का नकली स्क्रीनशॉट नहीं।

## Relevance और सफाई
- हिंदी/अंग्रेज़ी सवालों से सामान्य प्रश्नवाचक शब्द हटाकर provider query तैयार होती है।
- News RSS परिणाम सामान्य जानकारी वाले सवालों में नहीं मिलाए जाते; News intent पर News tab में आते हैं।
- परिणामों की title match को snippet match से अधिक महत्व देने वाली ranking है।
- RSS/HTML description से markup, script/style और raw anchor markup हटाकर plain text दिखाया जाता है।
- परिणामों को स्रोत के आधार पर All / News / Wikipedia / Web में filter किया जा सकता है।

## सीमाएँ
- यह पूर्ण वेब crawler या Google/Bing का replacement नहीं है।
- DuckDuckGo Lite HTML संरचना बदल सकती है।
- Google News RSS मुख्यतः समाचार परिणाम देता है, सामान्य वेब इंडेक्स नहीं।
- Search API key की जरूरत नहीं, लेकिन इंटरनेट जरूरी है।
- Search results की उपलब्धता और गुणवत्ता नेटवर्क तथा provider policies पर निर्भर है।

## Build / test status
Source changes integrated; ZIP integrity and static source checks are run before delivery. APK build and device runtime tests must be completed in Android Studio / GitHub Actions with Android SDK and Gradle dependencies available. No APK build or phone test is claimed by this source package alone.
