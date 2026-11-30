# AVY v0.6.2 – Home Search, Voice Search and Background Listening

## Changes in this source update
- Home screen now has a text search field, a microphone action, and a search action.
- Spoken search from the Home search microphone is sent to the independent AVY search results flow.
- General Home questions that are not recognized as local phone commands now use AVY Search instead of automatically calling Gemini. Gemini remains available from the Chat tab.
- Search results activity is presented as a dimmed, dialog-style popup and includes its own microphone button for voice search.
- The background microphone service remembers the user's explicit opt-in. If the user enabled background listening previously, AVY attempts to restore that service on the next app launch. Turning it off clears the preference.
- Microphone permission is still controlled by Android. AVY does not bypass permission or record secretly. If the user revokes permission, resets app permissions, or clears app data, Android may require permission again.
- Version updated to 0.6.2 (versionCode 18).

## Important platform limits
- Android/OEM battery management and speech-recognition provider behavior can still stop or throttle background recognition. Persistent listening uses a visible foreground-service notification and must remain user-controllable.
- This source has not been compiled or device-tested in this environment because Gradle 8.9 could not be downloaded (DNS/network unavailable). Build and test on the user's Windows/Android setup before treating this as release-ready.
