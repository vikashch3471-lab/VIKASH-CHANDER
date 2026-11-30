# AVY AI — Current Source Package v0.7.4

> **वर्तमान revision:** versionName `0.7.5`, versionCode `31`। इस revision में Smart Audio Device Manager जोड़ा गया है। नीचे का पुराना v0.3.9 विवरण ऐतिहासिक design/build notes के रूप में रखा गया है; उसे वर्तमान version metadata न मानें। मौजूदा UI/design baseline सुरक्षित है।

## v0.7.2 Smart Audio Device Manager
- Main, Background और Search Voice capture एक साझा audio route manager इस्तेमाल करते हैं।
- Android 12+ पर उपलब्ध communication devices में BLE/Bluetooth Hands-Free, wired और USB headset को प्राथमिकता से route request किया जाता है।
- Android 8–11 पर Bluetooth SCO best-effort request होता है; wired/USB route Android system पर छोड़ा जाता है।
- Mic pause/stop, screen close, device disconnect और service shutdown पर route clear/restore किया जाता है।
- यह SpeechRecognizer provider के actual input को force नहीं कर सकता; physical headset और phone पर route की पुष्टि जरूरी है। A2DP-only speaker में microphone input नहीं होता।

---

# AVY AI — Source Package v0.3.9

यह आपके मौजूदा AVY Android प्रोजेक्ट `com.avy.assistant` का अगला source revision है। मूल UI reference image, Robot artwork, चार-tab navigation और मौजूदा स्क्रीन संरचना को सुरक्षित रखा गया है। यह APK नहीं, Android Studio/GitHub Actions से build होने वाला source package है।

## डिजाइन लॉक — बिना आपकी अनुमति बदलाव नहीं

1. **Splash / Identity:** मौजूदा Neon Blue Robot artwork और AVY पहचान।
2. **Home:** AVY ब्रांड हेडर, Robot visual, हिंदी स्वागत संदेश, voice status, मुख्य microphone action, background listening control और quick actions।
3. **Chat:** Gemini AI chat, text input और voice input।
4. **Tools:** दो कॉलम में आठ मॉड्यूल — AI Chat, Voice System, Phone Control, App Manager, Internet Tools, Media, Productivity, Custom Commands।
5. **Settings:** Permissions, Security & Privacy, Banking Safe Mode, Voice & Language, AI Model, Gemini Connection Test, Theme, Advanced Settings, Updates, About।
6. **Navigation:** Home / Chat / Tools / Settings के चार स्थायी टैब।
7. **Visual style:** काला futuristic background, neon blue/cyan accents, blue borders, मौजूदा Robot logo और हिंदी-first labels।

मूल संदर्भ फ़ाइल `AVY_UI_Design_Reference.png` प्रोजेक्ट में रखी गई है।

## इस revision में शामिल

- GitHub Actions workflow और About स्क्रीन अब v0.3.9 / versionCode 10 से मेल खाते हैं; workflow में version consistency की preflight जाँच भी जोड़ी गई है।

- Android package ID `com.avy.assistant` बरकरार। Version `0.3.9`, versionCode `10`।
- Gemini API key फोन के Android Keystore AES/GCM के जरिए encrypt करके रखी जाती है। API key को GitHub, चैट या source code में न डालें।
- Gemini text request, Hindi/बहुभाषी speech recognition और Android Text-to-Speech का मौजूदा integration रखा गया है। Gemini model identifier source में `gemini-3.8-flash` है; वास्तविक API उपलब्धता/मॉडल access को build के बाद Connection Test से सत्यापित करना होगा।
- Foreground microphone service opt-in है; background listening के लिए उपयोगकर्ता को स्पष्ट रूप से Start दबाना और notification दिखना आवश्यक है। यह हमेशा चालू रहने वाला “Hey AVY” wake-word engine नहीं है।
- Alarm और timer Android Clock intents से खुलते हैं। Call action Dialer खोलता है; AVY बिना पुष्टि कॉल नहीं करती।
- Accessibility Service screen content पढ़ने की अनुमति (`canRetrieveWindowContent`) नहीं माँगती।
- Accessibility gestures और global navigation को सामान्य ऐप allowlist तक सीमित किया गया है: YouTube, YouTube Music, Chrome, WhatsApp, Facebook, Instagram, Gmail, Maps और Spotify।
- Google Pay, PhonePe, Paytm, BHIM और सूचीबद्ध बैंकिंग ऐप्स के package names के लिए Accessibility gesture/global action block है।
- About स्क्रीन पर सही attribution: “Designed & developed with ChatGPT AI assistance”; साथ में स्पष्ट है कि AVY OpenAI/ChatGPT का आधिकारिक ऐप नहीं है और वर्तमान AI answers Gemini API से आते हैं।

## बहुत जरूरी Google Pay सीमा

यह package-level control safeguard है, Google Pay compatibility bypass नहीं। Google Pay कुछ Android/Google Play Services versions पर किसी भी enabled third-party Accessibility Service की मौजूदगी को जोखिम मानकर payment block कर सकता है, भले AVY उस समय कोई gesture न चला रही हो। Android किसी सामान्य ऐप को अपनी Accessibility permission चुपचाप revoke करने नहीं देता। अगर Google Pay warning जारी रहे, तो सुरक्षित उपाय है Android Settings → Accessibility → Downloaded apps में AVY को payment करने से पहले manually OFF करना, फिर जरूरत पर वापस ON करना। कोई hidden bypass या Google Pay security circumvention implement नहीं किया गया है।

## Build कैसे होगा

GitHub Actions workflow: `.github/workflows/build-avy.yml`

1. इस ZIP को extract करें। Repository में `AVY_Android_Starter` folder के अंदर की सभी files repository root में रखें (या folder के contents को root पर upload करें)।
2. GitHub में Actions tab खोलें।
3. `Build AVY v0.7.5 APK` workflow चुनें और `Run workflow` दबाएँ।
4. सफल होने पर `AVY-v0.7.5-debug-apk` artifact डाउनलोड करें। उसके अंदर `app-debug.apk` होगा।

आवश्यक toolchain: JDK 17, Android SDK Platform 35, Gradle wrapper 8.9, Android Gradle Plugin 8.7.3।

## फोन पर पहली बार सेटअप

1. AVY install करके microphone permission दें।
2. Settings → AI Model में अपनी Google AI Studio API key सीधे ऐप में डालें। इसे किसी के साथ साझा न करें।
3. Settings → Gemini Connection Test चलाएँ।
4. Phone Control के लिए Android Accessibility Settings में AVY service स्वयं ON करें।
5. Background listening को Home screen के button से स्वयं Start करें; notification में Stop action उपलब्ध है।
6. यदि Google Pay payment block करे, AVY Accessibility को Android Settings से manually OFF करें और फोन restart करके फिर भुगतान जाँचें।

## क्या अभी verified नहीं है

- इस निर्माण वातावरण में Android SDK/Gradle distribution उपलब्ध नहीं था; इसलिए पूर्ण Gradle APK build और वास्तविक Android device QA इस ZIP के साथ दावा नहीं किया जा रहा।
- Google Pay/UPI पर वास्तविक फोन परीक्षण आवश्यक है। Allowlist और protected-package block Google Pay द्वारा Accessibility presence पर लगाए गए block को समाप्त करने की गारंटी नहीं देते।
- Speech recognition, Hindi male TTS voice, background microphone behavior फोन, installed speech provider, TTS engine, Android version और battery settings पर निर्भर हैं।
- Update manifest URL placeholder है; OTA updates अभी configure नहीं हैं।
- Commercial release से पहले Gemini API calls को authenticated backend के पीछे रखना, privacy policy, consent flow, abuse/rate limits, release signing और Play policy review करना जरूरी है।
- Debug APK signing को production release signing न समझें। Debug signature बदलने पर पुराने debug APK पर update fail हो सकता है।

## अगली build के बाद परीक्षण सूची

- [ ] GitHub Actions में assembleDebug सफल
- [ ] APK install / existing app update
- [ ] Gemini Connection Test
- [ ] Hindi speech recognition + TTS
- [ ] Foreground/background listening start-stop
- [ ] YouTube/Chrome/WhatsApp allowlisted navigation
- [ ] Google Pay payment test: यदि warning हो तो Accessibility OFF करके सुरक्षित भुगतान
- [ ] Phone reboot के बाद permissions और service status


## v0.4.0 Wake Phrase Update
Background listening now gates commands behind the spoken phrase **Hey AVY** (including common Hindi ASR spellings). This is SpeechRecognizer phrase gating, not a dedicated acoustic wake-word model. On-device recognition is preferred when Android reports it available; otherwise the system recognizer is used with an offline preference hint. See `AVY_v0.4.0_WAKE_PHRASE_NOTES_HI.md` for limitations and device test steps.


## v0.5.0 — Incoming-call controls and microphone coordination
- Added Android Telecom InCallService for answer/reject controls, subject to the user's explicit Default Phone App role selection.
- Added voice commands `कॉल उठाओ` and `कॉल काटो` for Telecom-managed incoming calls.
- Added best-effort AudioRecordingCallback pause/resume for selected apps on Android 10+.
- Improved on-device speech recognizer fallback when Hindi language support is unavailable.
- Important: this is not a dedicated Hey AVY keyword model, not universal microphone detection, and not a full replacement dialer. See `AVY_v0.5.0_VOICE_CALL_CONTROLS_NOTES_HI.md`.


## v0.5.1 — Android call/audio-mode coordination
- InCallService अब कॉल ringing/active/disconnected स्थिति AVY voice service को भेजता है।
- कॉल के दौरान AVY का SpeechRecognizer रोकता है और कॉल खत्म होने के बाद सुनना फिर शुरू करता है।
- Android Telecom के चुने हुए call audio route (Bluetooth, wired, speaker आदि) की स्थिति callback से पढ़ता है; AVY खुद route force नहीं करती, इसलिए Android की Bluetooth routing बनी रहती है।
- AudioDeviceCallback से Bluetooth/wired/speaker output device जुड़ने और हटने पर ऑडियो वातावरण फिर जाँचा जाता है।
- AVY अपना अलग incoming-call UI घोषित नहीं करती; Android का अपना call UI उपयोग होता है।
- सीमा: Bluetooth के जरिए कॉल उठाना/बात करना Android Telecom और चुने हुए Default Phone App role पर निर्भर है। रिंगिंग के दौरान AVY mic pause करती है, इसलिए “कॉल उठाओ” की आवाज़ हर फोन पर सुन पाना सुनिश्चित नहीं; notification/system headset call button अधिक भरोसेमंद हैं।
- Build और Motorola device test अभी बाकी हैं।


## v0.5.3 कॉल और ऑडियो सुधार चेकपॉइंट
- Incoming call के दौरान voice answer/reject के लिए listening को best-effort चालू रखा जाता है; connected/dialing call पर AVY microphone रोकती है।
- Notification answer/reject controls सुरक्षित fallback हैं; Android system in-call UI और ringtone संभालता है।
- Telecom call tracking ringing call को प्राथमिकता देता है और disconnected call पर callback हटाता है।
- Bluetooth/wired input और output device presence अलग-अलग लॉग होती है; call route Android Telecom के नियंत्रण में रहता है।
- वास्तविक Android फोन और Bluetooth परीक्षण अभी आवश्यक है।


## v0.7.0 Voice Update
Foreground और background microphone ownership को single-recognizer handoff में बदला गया है। विवरण: `AVY_v0.7.0_VOICE_MIC_HANDOFF_FIX_HI.md`।


## v0.7.4 Bluetooth permission/route safety

Android 12+ के लिए `BLUETOOTH_CONNECT` permission को Settings से उपयोगकर्ता की सहमति लेकर माँगा जाता है। अनुमति न होने पर Bluetooth endpoints inspect/select नहीं किए जाते और Android का default route इस्तेमाल होता है। BLE/SCO route के लिए input endpoint की उपलब्धता भी जाँची जाती है। विवरण: `AVY_v0.7.4_BLUETOOTH_PERMISSION_ROUTE_FIX_HI.md`।


## v0.7.4 – UPI Safety & Accessibility coexistence
- Accessibility receives foreground package transitions across apps so a previous allowlisted app cannot remain as stale foreground state after switching to Google Pay or another app.
- AVY blocks gestures/scrolling in protected financial apps. Safe global navigation is permitted outside protected financial apps, including leaving a payment screen.
- Voice command `UPI Safe Mode` / `GPay Safe Mode` opens Android Accessibility Settings with a clear instruction to turn AVY Accessibility OFF before using Google Pay/UPI. Android does not allow an ordinary app to silently disable its own accessibility service; user action is required.
- Bluetooth audio routing code is unchanged from v0.7.3.


## v0.7.5 – Android Capability Status foundation
- Settings में नया `AVY Capability Status` कार्ड जोड़ा गया है।
- यह माइक्रोफोन, Bluetooth Connect, Notifications, Accessibility connection, Background Voice Service और Gemini API Key की वर्तमान स्थिति दिखाता है।
- Background Voice Service की स्थिति live service instance से जाँची जाती है; केवल saved preference को running status नहीं माना जाता।
- यह diagnostic foundation है; इससे Android की system restrictions bypass नहीं होतीं और हर device पर हर control की गारंटी नहीं मिलती।
- Bluetooth audio routing implementation v0.7.4 से अपरिवर्तित रखी गई है।
