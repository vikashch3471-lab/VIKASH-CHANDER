# AVY v0.7.1 – Microphone Handoff and CI Validation Fix

## इस अपडेट में ठीक किए गए मुद्दे

1. Search Results Screen का Voice Search अब Background Listening Service से microphone ownership स्पष्ट रूप से लेता है।
2. Search Voice शुरू होने से पहले Background SpeechRecognizer को cancel किया जाता है और उसकी auto-restart queue रोक दी जाती है।
3. Search Voice के परिणाम, त्रुटि, start failure और Activity बंद होने—सभी रास्तों पर Background Mic वापस चालू करने का प्रयास होता है।
4. Background Service foreground microphone pause के दौरान अपनी listen loop दोबारा शुरू नहीं करता।
5. Pause के समय startup timeout हटाया जाता है ताकि foreground voice capture के दौरान background service गलत तरीके से स्वयं बंद न हो।
6. GitHub Actions validation अब versionName 0.7.1 / versionCode 27 जाँचता है और mic handoff के आवश्यक methods भी verify करता है।

## सीमाएँ / परीक्षण

- Source-level checks और ZIP integrity किए गए हैं।
- Android APK compilation और Motorola device पर वास्तविक microphone handoff परीक्षण अभी आवश्यक हैं।
- Android/OEM microphone privacy arbitration, phone calls और अन्य apps के microphone use पर AVY को pause कर सकता है।
- Background listening केवल उपयोगकर्ता की स्पष्ट अनुमति और दिखाई देने वाली foreground-service notification के साथ चलना चाहिए।
