# AVY v0.5.0 — Voice routing and incoming call controls

## Implemented in source
1. Wake phrase gate remains in the background recognizer: commands are executed only after a recognized "Hey AVY" / supported Hindi ASR spelling. This is NOT a custom neural keyword-spotting model. The app still depends on Android SpeechRecognizer and the installed recognition provider.
2. Offline recognition handling: prefers Android on-device recognizer when the device exposes it; requests offline recognition. If on-device creation fails or reports unsupported/unavailable language, it falls back to Android system recognizer. This fallback may use network and is not proof of offline Hindi model availability.
3. External microphone observer: on Android 10+, registers AudioRecordingCallback and pauses AVY when the reported active recording configuration belongs to a small allowlist of common apps (WhatsApp, Facebook, Instagram, YouTube, ChatGPT), then resumes when no allowlisted recording is reported. Android/OEM privacy visibility may omit external apps; therefore it is best-effort, not universal.
4. Incoming calls: added InCallService with answer/reject notification actions and voice commands "कॉल उठाओ"/"कॉल काटो". Added Default Phone App role request in AVY Settings. Android requires the user to explicitly select AVY as the default phone app. Carrier, OEM and role eligibility can vary.

## Not implemented / must not be represented as complete
- A dedicated custom Hey AVY neural wake-word model with a local acoustic model file and always-on low-power keyword spotting. SpeechRecognizer phrase gating is not equivalent.
- Guaranteed screen-off wake-word operation on every Android 17/Motorola power state.
- Universal detection of every other app's microphone; AudioRecordingCallback may not reveal all capture sessions.
- Full replacement dialer UX and all carrier/IMS/VoIP call types. InCallService applies to Android Telecom-managed cellular calls when AVY is accepted as default dialer.
- Runtime testing on the user's Motorola Edge 60 Fusion and successful APK compilation.

## User setup needed
- Grant microphone permission and explicitly start AVY's foreground microphone service from the visible app.
- In AVY Settings, select "कॉल उठाने की अनुमति" and accept Android's Default Phone App role prompt.
- Keep Android microphone privacy indicator/foreground service notification visible. Do not disable Play Protect.
- For offline Hindi, install/download the Hindi speech recognition language pack in the phone's speech services if the provider offers it. The app cannot silently install a system model.

## Verification status
- Static XML parsing and ZIP archive integrity can be verified locally.
- GitHub Actions build and physical device tests remain necessary. No APK compile or device test is claimed by this source-only package.
