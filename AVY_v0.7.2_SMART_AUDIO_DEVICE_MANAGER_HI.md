# AVY v0.7.2 – Smart Audio Device Manager

## शामिल सुधार
- नया `AvyAudioDeviceManager` फोन, Bluetooth Hands-Free, BLE headset, wired और USB audio devices की उपलब्धता जाँचता है।
- Android 12+ पर उपलब्ध communication route में BLE headset, Bluetooth SCO, wired headset और USB headset को प्राथमिकता देता है।
- Android 8–11 पर Bluetooth SCO route का best-effort अनुरोध करता है; wired/USB routing Android पर छोड़ी जाती है।
- MainActivity, background listening service और Search Voice सभी एक ही route manager इस्तेमाल करते हैं।
- Mic pause/stop, Search screen बंद होने, बाहरी app द्वारा mic silence होने और service destroy पर audio route release/restore होता है।
- Device attach/detach पर सक्रिय capture का route refresh होता है।
- `MODIFY_AUDIO_SETTINGS` और पुराने Android के लिए legacy `BLUETOOTH` permission जोड़ी गई।

## Android की वास्तविक सीमाएँ
- `SpeechRecognizer` का capture provider/System service करता है। AVY उपलब्ध devices और communication route का अनुरोध कर सकता है, लेकिन हर OEM/provider पर चुने हुए Bluetooth/USB input की गारंटी नहीं दे सकता।
- A2DP speaker-only device microphone input नहीं देता। Bluetooth Hands-Free/LE Audio headset में mic profile उपलब्ध होना चाहिए।
- Android/फोन कॉल, कैमरा, दूसरे ऐप की mic priority, battery restrictions और OEM policy के दौरान सिस्टम AVY को रोक सकता है।
- Bluetooth route का वास्तविक परीक्षण physical headset के साथ करना आवश्यक है।

## Version
- versionName: 0.7.2
- versionCode: 28
