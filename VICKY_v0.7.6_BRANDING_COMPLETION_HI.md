# VICKY v0.7.6 — Branding Completion Report (Hindi)

## किए गए बदलाव
- Android launcher/app display name: `VICKY AI`
- Accessibility service label: `VICKY Phone Control`
- Main app prompt, stop-command phrases, search prefix stripping, update speech prompt: VICKY.
- Launcher logo PNG और foreground icon PNG में AVY wordmark को VICKY किया।
- GitHub Actions workflow का नाम `build-vicky.yml` और workflow display name `Build VICKY v0.7.6 APK` किया।
- Root Gradle project name `VICKY`।
- वर्तमान README/integration/audit दस्तावेज़ों में VICKY ब्रांडिंग रखी।

## जानबूझकर सुरक्षित रखे गए आंतरिक नाम
- `applicationId` और `namespace`: `com.avy.assistant`
- Kotlin package: `com.avy.assistant`
- मौजूदा Kotlin class/resource identifiers जैसे `AvyListeningService`, `AvyAudioDeviceManager`, `avy_logo`, `avy_settings`।
इनको अभी rename करने से पुराने installed app के update/signature, stored preferences, manifest component references और source compatibility टूट सकती है। ये यूज़र को दिखने वाला AVY ब्रांड नहीं हैं।
- पुराने "AVY" wake aliases को parser में compatibility के लिए स्वीकार किया गया है; मुख्य wake phrase `Hey Vicky` ही है।
- पुराने historical changelog filenames/content को इतिहास के रूप में रखा गया है।

## जाँच
- ZIP integrity test: पास।
- आवश्यक Android manifest, Gradle, Kotlin, Sherpa model, workflow और logo assets मौजूद।
- ऐप label और service label VICKY।
- Workflow में VICKY v0.7.6 नाम और versionCode 32।
- APK build/फोन परीक्षण इस पैकेज में नहीं किया गया; लैपटॉप पर Gradle Sync/build और डिवाइस परीक्षण अभी बाकी है।
