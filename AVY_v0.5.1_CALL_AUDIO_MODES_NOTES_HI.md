# AVY v0.5.1 — कॉल और Android ऑडियो मोड

## जो source में जोड़ा गया
1. Telecom InCallService incoming/active/disconnected call state AVY voice service को broadcast करता है।
2. कॉल ringing/active रहने पर AVY SpeechRecognizer cancel/pause होता है; कॉल हटने पर लगभग 1.4 सेकंड बाद listening फिर schedule होती है।
3. Android Telecom `CallAudioState` से current route और supported routes पढ़े जाते हैं। AVY Bluetooth/speaker route को force नहीं करती; Android का चुना route कायम रहता है।
4. `AudioDeviceCallback` Bluetooth, wired/USB headset और built-in speaker output device जुड़ने/हटने पर environment re-check करता है।
5. Manifest में `IN_CALL_SERVICE_UI=false` किया गया है ताकि Android का system call UI उपयोग हो; AVY अपना अधूरा call UI घोषित न करे।

## उपयोग के लिए आवश्यक
- AVY को Android में Default Phone App role देना होगा, अन्यथा InCallService को cellular call control नहीं मिलेगा।
- Microphone permission और AVY की foreground voice service चालू होनी चाहिए।
- Bluetooth headset/speaker को Android Settings में पहले से pair/connect करें। कॉल के दौरान Android का Bluetooth route selection ही authoritative है।
- Incoming call notification में AVY के Answer/Reject actions उपलब्ध होंगे जब Android AVY को InCallService के रूप में bind करेगा।

## सीमाएँ / ईमानदार स्थिति
- कॉल के दौरान AVY अपना microphone रोकती है; इसलिए रिंगिंग के समय बोली गई “Hey AVY, कॉल उठाओ” हर डिवाइस पर पहचानी नहीं जा सकेगी। Notification action या Bluetooth headset का physical call button अधिक भरोसेमंद है।
- Bluetooth device change callback output device changes को देखता है; यह Bluetooth microphone/SCO audio routing की पूर्ण गारंटी नहीं देता। Telecom ही call input/output route संभालता है।
- यह बदलाव source-level है। Gradle build network restriction के कारण नहीं चला और Motorola Edge 60 Fusion पर physical test नहीं हुआ।
