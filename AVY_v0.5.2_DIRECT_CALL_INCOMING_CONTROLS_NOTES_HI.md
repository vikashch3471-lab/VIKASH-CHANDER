# AVY v0.5.2 – Direct Outgoing Calls + Incoming Call Controls

## इस संस्करण में बदलाव
- वॉइस कमांड से मिले नंबर/कॉन्टैक्ट के लिए `TelecomManager.placeCall()` का उपयोग।
- सीधी कॉल केवल तभी शुरू होगी जब Android की `CALL_PHONE` runtime permission पहले से दी गई हो।
- अनुमति न होने पर AVY सुरक्षित रूप से Android Dialer खोलेगी; permission को चुपके से bypass नहीं करेगी।
- Settings में अलग `सीधे कॉल लगाने की अनुमति` विकल्प जोड़ा गया है।
- Incoming call answer/reject के लिए मौजूदा `InCallService` तथा notification actions बरकरार; Default Phone App role जरूरी है।
- Version 0.5.2 / versionCode 14; GitHub Actions workflow validation अपडेट।

## फोन पर जरूरी सेटअप
1. AVY खोलें → Settings → `सीधे कॉल लगाने की अनुमति` → Android अनुमति Allow करें।
2. AVY खोलें → Settings → `कॉल उठाने की अनुमति` → AVY को Default Phone App चुनें।
3. Android Settings में AVY की Notifications अनुमति चालू रखें ताकि Answer/Reject notification actions दिखाई दे सकें।
4. पहले किसी सुरक्षित टेस्ट नंबर पर कॉल लगाकर जाँचें।

## सीमाएँ / ईमानदार स्थिति
- Incoming cellular call का Answer/Reject Android Telecom `InCallService` से नियंत्रित होता है; AVY को Default Phone App चुने बिना यह सेवा उपलब्ध नहीं होगी।
- रिंगिंग के समय Android/मोबाइल नेटवर्क माइक्रोफोन को कॉल सिस्टम के लिए आरक्षित कर सकता है। इसलिए “कॉल उठाओ/काटो” बोलकर सुन पाना हर डिवाइस/हेडसेट पर सुनिश्चित नहीं है। Android incoming-call UI और AVY notification के Answer/Reject बटन भरोसेमंद विकल्प हैं; Bluetooth हेडसेट का call button भी इस्तेमाल किया जा सकता है।
- `TelecomManager.placeCall()` और call actions का वास्तविक व्यवहार Motorola Edge 60 Fusion पर physical test होना बाकी है।
- इस source ZIP में APK शामिल नहीं है। Gradle/GitHub Actions build सफल होने के बाद ही APK को verified कहा जा सकता है।
- सीधी कॉल बिना डायलर confirmation के लग सकती है; इसे केवल स्पष्ट user voice command और Android permission के बाद ही चलाया जाता है।
