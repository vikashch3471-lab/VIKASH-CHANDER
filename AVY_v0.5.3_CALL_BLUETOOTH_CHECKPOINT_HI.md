# AVY v0.5.3 – Call & Bluetooth checkpoint

## इस checkpoint में बदलाव
- InCallService अब ringing call को प्राथमिकता देता है; multi-call tracking में ringing call पर Answer/Reject भेजने की कोशिश होती है।
- Call callback को DISCONNECTED/removed पर unregister किया जाता है और service destroy पर cleanup होता है।
- Incoming ringing के दौरान AVY का voice listener best-effort चालू रहता है, ताकि “कॉल उठाओ/काटो” सुना जा सके। Call connected/dialing होने पर AVY mic रोकती है।
- Notification में Answer/Reject बटन fallback हैं।
- Android की system in-call UI और ringtone को सक्रिय रखा गया है (`IN_CALL_SERVICE_UI=false`, `IN_CALL_SERVICE_RINGING=false`)।
- Bluetooth/Wired input और output devices अलग-अलग log होते हैं। AVY कॉल audio route को जबरन नहीं बदलती; Android Telecom और headset के call buttons route/answer controls संभालते हैं।
- Direct outgoing calls `TelecomManager.placeCall()` से तभी जब `CALL_PHONE` runtime permission granted हो; अन्यथा Dialer fallback रहता है।

## सीमाएँ / परीक्षण जरूरी
- SpeechRecognizer ringing के दौरान microphone capture दे या न दे, यह Android/OEM/audio routing पर निर्भर है। Voice answer/reject की गारंटी नहीं; notification/system UI/BT headset button fallback है।
- Bluetooth media speaker (A2DP) और Bluetooth hands-free call profile (HFP/SCO/BLE) अलग होते हैं। केवल output speaker जुड़ा होना Bluetooth call microphone उपलब्ध होने का प्रमाण नहीं।
- Real phone calls, dual-SIM, Bluetooth HFP/BLE, wired headset, screen locked, app process restart और permissions के tests अभी नहीं हुए।
- Gradle build इस environment में network/DNS के कारण verify नहीं हो पाया; APK success का दावा नहीं किया गया।
