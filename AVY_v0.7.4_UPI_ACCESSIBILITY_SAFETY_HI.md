# AVY v0.7.4 – UPI Safety & Accessibility Coexistence

## Version
- versionName: 0.7.4
- versionCode: 30

## बदलाव
- Accessibility service अब सभी foreground package transition events सुनती है; केवल चुने हुए ऐप्स की event filter नहीं है। इससे Google Pay या किसी दूसरे ऐप पर जाने के बाद पुराना allowlisted foreground package stale नहीं रहेगा।
- इन protected apps में AVY tap, swipe और scroll actions नहीं चलाता।
- Back/Home/Recents/Notifications/Quick Settings जैसे global navigation actions protected payment app के foreground में block रहते हैं; अन्य foreground apps में उपलब्ध रहते हैं।
- Voice command: `UPI Safe Mode`, `GPay Safe Mode`, `यूपीआई सुरक्षित मोड` या `गूगल पे सुरक्षित मोड` Android Accessibility Settings खोलता है। Google Pay/UPI इस्तेमाल करने से पहले AVY Accessibility को OFF करना उपयोगकर्ता के हाथ में रहेगा।

## जरूरी Android सीमा
Android किसी सामान्य ऐप को चुपचाप अपनी Accessibility Service बंद करने की अनुमति नहीं देता। इसलिए AVY अपने-आप GPay के समय Accessibility OFF करने का दावा नहीं करता। Payment apps की सुरक्षा चेतावनी से बचने का भरोसेमंद तरीका है कि भुगतान से पहले Android Settings में AVY Accessibility को OFF करें और फोन कंट्रोल चाहिए तो बाद में ON करें।

## Bluetooth सुरक्षा
`AvyAudioDeviceManager.kt`, Bluetooth permissions और audio handover implementation को इस revision में नहीं बदला गया है।

## टेस्टिंग
Source-level/static checks ही इस पैकेज में किए जा सकते हैं। APK compilation और असली Google Pay/PhonePe, Bluetooth headset तथा phone-call testing GitHub Actions/भौतिक फोन पर करनी होगी।
