# AVY v0.7.0 – Voice & Microphone Reliability Update

## क्या बदला
- Foreground Activity और background foreground-service अब एक साथ SpeechRecognizer नहीं चलाते। Background मोड शुरू करने से पहले Activity recognizer cancel + destroy होता है।
- Background सेवा के बंद/फेल होने पर Activity recognizer फिर बनाया जाता है और auto-listening वापस शुरू होती है।
- Background listening stop notification/action से explicit STOP intent के जरिए होता है; status broadcast से UI और preference sync होते हैं।
- `AudioRecordingConfiguration` की `configs.size > 1` heuristic हटाई। Android speech provider एक session के लिए कई recording configs दिखा सकता है; अब केवल `isClientSilenced` को mic-arbitration pause signal माना जाता है।
- Offline Hindi model न होने पर recognition बंद न हो, इसलिए system provider को online/offline mode चुनने दिया जाता है।
- Foreground recognizer के ERROR_CLIENT / ERROR_RECOGNIZER_BUSY / लगातार errors पर recognizer recreate होता है।
- Background mode चालू होने पर main mic button दूसरा recognizer शुरू करने की कोशिश नहीं करता; UI Hey AVY wake phrase बताती है।

## सीमाएँ
- Android/iOS नहीं, Android OS और OEM microphone privacy rules के कारण कोई ऐप हर समय सुनने की गारंटी नहीं दे सकता। Calls, camera, other apps with microphone priority, battery restrictions, force-stop और Android restrictions के दौरान AVY pause हो सकता है।
- यह wake phrase Android SpeechRecognizer पर आधारित है, dedicated low-power hotword DSP नहीं; इसलिए battery और provider behavior अलग-अलग हो सकते हैं।
- वास्तविक Motorola device test और Android compilation के बिना इसे fully verified नहीं कहा जा सकता।
