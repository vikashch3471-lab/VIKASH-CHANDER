# AVY v0.7.3 – Bluetooth Permission and Route Safety Fix

## इस अपडेट में किए गए बदलाव
- versionName `0.7.3`, versionCode `29`।
- Android 12+ के लिए `BLUETOOTH_CONNECT` manifest permission जोड़ी।
- Settings में उपयोगकर्ता-नियंत्रित Bluetooth microphone permission action जोड़ा; AVY बिना अनुमति mic capture रोकता नहीं है।
- Android 12+ पर Bluetooth communication endpoints तभी inspect/select होंगे जब `BLUETOOTH_CONNECT` runtime permission मिली हो।
- BLE/SCO route चुनने से पहले उसी device type का वास्तविक input endpoint उपलब्ध होना जरूरी है।
- Bluetooth अनुमति न मिलने पर AVY स्पष्ट fallback status के साथ Android default audio route इस्तेमाल करेगा।
- GitHub Actions workflow अब v0.7.3 metadata और Bluetooth permission wiring validate करता है।

## बरकरार व्यवहार
- Main, Background और Search Voice एक ही `AvyAudioDeviceManager` उपयोग करते हैं।
- बाहरी app mic priority, phone call, service stop और device attach/detach पर मौजूदा handoff/route release behavior बरकरार है।
- UPI/Banking safe mode और मौजूदा Neon Blue UI में बदलाव नहीं किया गया।

## परीक्षण स्थिति
- ZIP integrity और source-level checks किए जा सकते हैं।
- Android APK compilation के लिए GitHub Actions चलाना आवश्यक है।
- Bluetooth SCO/BLE, wired/USB input और वास्तविक microphone handoff का अंतिम सत्यापन physical Android device/headset पर ही होगा।
- Android `SpeechRecognizer` provider चुने हुए input route को हर OEM पर मानने की गारंटी नहीं देता।
