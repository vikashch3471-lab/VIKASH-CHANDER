# VICKY v0.7.6 — Sherpa-ONNX Wake Word Integration

## बदलाव
- Sherpa-ONNX v2.0.3 dependency जोड़ी गई है (Kotlin API + matching Android JNI runtime).
- `SherpaWakeWordEngine.kt` जोड़ा गया है: 16 kHz mono AudioRecord, KeywordSpotter, stream decode/reset और wake callback.
- `AvyListeningService` अब पहले Sherpa से `Hey Vicky` सुनती है; wake detection के बाद AudioRecord छोड़कर Android SpeechRecognizer से कमांड लेती है.
- कमांड/ TTS के बाद KWS फिर शुरू होता है. कॉल, external microphone use और foreground mic handoff पर KWS रोकने के hooks जोड़े गए हैं.
- applicationId `com.avy.assistant` जानबूझकर नहीं बदला गया ताकि मौजूदा इंस्टॉल/अपडेट पहचान बनी रहे.

## मॉडल और सीमा
मौजूदा मॉडल `zipformer-zh-en-3M-2025-12-20` है। Keyword `HH EY1 V IH1 K IY0 @HEY_VICKY` है। यह Hindi wake-word model नहीं है; “Hey Vicky” अंग्रेज़ी phonetic pronunciation पर ही फोन पर टेस्ट किया जाना चाहिए।

## Build
Gradle में JitPack repository और `com.github.k2-fsa:sherpa-onnx:v2.0.3` dependency है। स्थानीय `jniLibs` हटाए गए हैं ताकि Sherpa artifact से आए JNI binaries के साथ duplicate native-library packaging conflict न हो। पहली बार Gradle sync/build के लिए इंटरनेट आवश्यक है।

## Test checklist
1. ऐप इंस्टॉल कर RECORD_AUDIO अनुमति दें और foreground listening चालू करें।
2. Notification में “Hey Vicky” status देखें।
3. “Hey Vicky” बोलें; उसके बाद Hindi/English command दें।
4. YouTube/अन्य mic app, incoming call, Bluetooth headset और Search Voice handoff पर pause/resume जाँचें।
5. UPI/banking safe mode और accessibility protected-app behavior को regression-test करें।

यह source package है, APK नहीं। इस वातावरण में Android Gradle build/device runtime test नहीं किया गया।
