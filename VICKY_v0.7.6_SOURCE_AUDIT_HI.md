# VICKY v0.7.6 — स्रोत पैकेज की दूसरी जाँच

## किए गए सुधार
- Sherpa-ONNX v2.0.3 की आधिकारिक JitPack dependency और repository की पुष्टि की।
- `SherpaWakeWordEngine.kt` मौजूद है और `AvyListeningService.kt` से wake-word flow जुड़ा हुआ है।
- हर नए wake-listen cycle से पहले पुराने `OnlineStream` को release करने का cleanup जोड़ा, ताकि बार-बार wake होने पर native memory leak न हो।
- GitHub Actions workflow को VICKY v0.7.6, versionCode 32 और नए Sherpa asset checks के अनुसार ठीक किया।
- पुराने duplicate `avy_kws` asset folder को हटाया; service `avy_kws_model` का उपयोग करती है।
- command cleanup में पुराने “Hey AVY” के बजाय “Hey Vicky” और सामान्य हिंदी spellings जोड़ीं।
- AndroidManifest, strings और accessibility XML parse checks पास हुए।
- ZIP integrity check पास हुई।

## जाँच परिणाम
- Sherpa dependency: मौजूद
- JitPack repository: मौजूद
- Kotlin KWS engine: मौजूद
- Listening Service integration: मौजूद
- Encoder/decoder/joiner/tokens/keywords assets: मौजूद
- GitHub Actions में v0.7.6 checks: मौजूद
- पुराने UPI safety, call और Bluetooth स्रोत फाइलें पैकेज में बरकरार

## अभी क्या प्रमाणित नहीं है
- इस वातावरण में Android Gradle build / Kotlin compile नहीं चलाया गया।
- फोन पर microphone capture, वास्तविक wake-word detection, call/Bluetooth handoff का परीक्षण नहीं हुआ।
- मौजूदा `zipformer-zh-en` मॉडल English/Chinese परिवार का है; “Hey Vicky” की पहचान फोन पर जाँचना बाकी है। हिंदी उच्चारण की पहचान की गारंटी नहीं है।
- Android के नए versions/OEM battery restrictions के कारण हमेशा-बैकग्राउंड माइक्रोफोन व्यवहार डिवाइस के अनुसार बदल सकता है।

## ईमानदार स्थिति
यह ZIP स्रोत-स्तर पर संशोधित और static-checked है; इसे compile-tested या phone-tested APK न समझें। अगला चरण लैपटॉप पर Gradle Sync/Build और फिर फोन पर wake-word व microphone handoff test है।
