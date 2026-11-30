# AVY v0.7.5 — Android Capability Status (हिंदी)

## इस build में क्या बदला
- Settings में `AVY Capability Status` जोड़ा गया है।
- माइक्रोफोन, Bluetooth Connect, Notifications, Accessibility Service connection, Background Voice Service और Gemini API Key की वर्तमान स्थिति दिखाई जाती है।
- Background service की स्थिति live service instance से जाँची जाती है, ताकि पुरानी saved preference को चालू सेवा न समझा जाए।
- UPI सुरक्षा और मौजूदा Bluetooth Audio Manager को यथावत रखा गया है।

## यह क्या नहीं करता
- Android की Accessibility permission को अपने आप ON/OFF नहीं करता।
- GPay/PhonePe की security checks को bypass नहीं करता।
- Android की microphone, background execution या OEM restrictions को हटाता नहीं है।
- हर Android फोन पर सभी फीचर्स उपलब्ध होने की गारंटी नहीं देता।

## अगला तकनीकी चरण
1. Android Default Assistant / VoiceInteractionService integration की feasibility और implementation।
2. Command engine को modular बनाना: app launch, calls, messaging, audio, camera, settings, accessibility actions।
3. Permission और risk policy को central security layer में लाना।
4. Supported app actions की विस्तृत allowlist और banking/UPI denylist परीक्षण।
5. अलग-अलग Android OEM और versions पर compatibility matrix।

## परीक्षण स्थिति
Source-level checks किए जा सकते हैं; APK compilation और वास्तविक फोन परीक्षण GitHub Actions तथा Android डिवाइस पर आवश्यक हैं।
