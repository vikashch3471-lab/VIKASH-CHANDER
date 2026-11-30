# AVY v0.4.0 — Wake Phrase Preview (Hindi)

## इस build में क्या जोड़ा गया
- Background listening service अब ambient speech को command की तरह execute नहीं करती।
- पहले "Hey AVY" (और ASR के सामान्य Hindi renderings "हे एवी"/"हे अवी") सुनना आवश्यक है।
- एक ही वाक्य में "Hey AVY, समय बताओ" या पहले "Hey AVY", फिर 8 सेकंड के भीतर command बोल सकते हैं।
- Android 12+ पर उपलब्ध होने पर on-device SpeechRecognizer चुना जाता है; अन्यथा Android का default recognizer fallback है।
- `EXTRA_PREFER_OFFLINE` का अनुरोध किया गया है; recognizer/provider इसे मानने की गारंटी नहीं देता।
- Version 0.4.0 / versionCode 11.

## महत्वपूर्ण तकनीकी सीमा
यह dedicated always-on neural wake-word engine (जैसे custom Hey AVY acoustic model) नहीं है। यह Android SpeechRecognizer के phrase results पर wake phrase gate है। इसलिए:
- Recognition accuracy, Hindi availability, network use, screen-off behavior और OEM battery management डिवाइस/recognizer पर निर्भर हैं।
- Android microphone foreground service को उपयोगकर्ता को ऐप खोलकर स्पष्ट रूप से चालू करना होगा। Android 14+ में background से microphone FGS शुरू करने पर प्रतिबंध हैं।
- Notification और Android microphone privacy indicator दिखाई देंगे; कोई stealth recording नहीं।
- दूसरे ऐप के microphone use की सार्वभौमिक पहचान और pause/resume इस build में implement नहीं है।
- Telecom `InCallService`, default dialer role और call-answer UI implement नहीं हैं। AVY अभी system dialer handoff करता है; user call confirm करता है।
- Camera अभी system camera UI खोलता है; user shutter दबाकर photo लेता है।
- Gemini API live response तथा physical-device test अभी बाकी हैं।

## फोन पर टेस्ट
1. APK install करें और microphone permission दें।
2. AVY खोलकर Background Listening चालू करें; notification दिखाई देनी चाहिए।
3. "Hey AVY, समय बताओ" बोलें।
4. फिर "Hey AVY" बोलें; AVY के "जी, बोलिए" के बाद 8 सेकंड में "यूट्यूब खोलो" बोलें।
5. बिना Hey AVY के बोली गई सामान्य बात पर कोई फोन command execute नहीं होनी चाहिए।
6. स्क्रीन लॉक, battery saver और अलग-अलग ऐप microphone के साथ व्यवहार दर्ज करें।

## Build verification
Source archive integrity, XML/YAML static checks किये जा सकते हैं; Android APK compile और device execution अलग से GitHub Actions/फोन पर verify करना आवश्यक है।
