# Bondhu install guide

Bondhu is a sideloaded Android app. It is not on the Play Store. You install it from a file.

## What you need

- An Android phone with Android 8.0 or newer (API 26).
- A computer with the project folder, or a copy of `dist/bondhu-debug.apk`.
- An API key from one of the four providers (Gemini, OpenRouter, Anthropic, or an OpenAI-compatible server).

## Build the APK

The toolchain lives in `$HOME/android-toolchain` (JDK 17, Android SDK 35, Gradle wrapper).

```bash
cd /path/to/bondhu
./build.sh
```

The script writes `local.properties`, runs `./gradlew assembleDebug`, and copies the result to:

```
dist/bondhu-debug.apk
```

For a release build that is not signed for the store:

```bash
JAVA_HOME=$HOME/android-toolchain/jdk \
ANDROID_HOME=$HOME/android-toolchain/sdk \
./gradlew assembleRelease
```

That file is unsigned. You must sign it with your own key before you install it.

## Install the APK

Option A, with a cable:

```bash
adb install -r dist/bondhu-debug.apk
```

Option B, without a cable:

1. Copy `bondhu-debug.apk` to the phone.
2. Tap the file in the Files app.
3. Allow installs from that app when Android asks.
4. Confirm the install in Android's own dialog.

Inside the app there is a second path: **Self-update → New version → Pick an APK**. It opens the same Android installer. Bondhu does not install anything by itself.

## First start

1. Pick the app language (English or বাংলা).
2. Read the permission pages. Every page explains what the permission is for.
3. Open **Providers** and paste one API key. It is stored in the Android Keystore, not in the APK and not in the DataStore file.
4. Send a first message in Chat.

## What each permission is for

| Permission | Why the app asks |
| --- | --- |
| Internet | Calls the model provider. |
| Accessibility service | Reads the screen and taps or types for you. It is off until you turn it on, and it is the only way Bondhu can act in other apps. |
| Display over other apps | Shows the floating bubble and cursor. |
| Notifications (Android 13+) | Reminders, check-ins, and the bubble's own notice. |
| Exact alarms | A reminder at the exact minute. Without it the reminder may come late. |
| SMS | Optional reply after a rejected call. It is off by default, and you confirm it once with a clear note. |
| Contacts | Tells a known caller from an unknown one for call screening. |
| Call screening role | Lets Bondhu reject or silence calls. Bondhu never answers a call. |
| Photos and files | Attach an image to a chat, and pick folders for the Files screen. Picked folders are kept with a persistable permission. |

Bondhu does not ask for the default phone app role or the default assistant role.

## Known limits

- No always-on wake word. That needs the default assistant role, which Bondhu does not ask for.
- Call screening needs Android 10 or newer.
- Check-ins run on WorkManager timing, so they can arrive later than the chosen interval.
- Bondhu cannot change its own code, layout, manifest or permissions while it runs. A code change needs a new build and a new install.
- Device behaviour (alarms, calls, accessibility, installs) must be checked on a real phone. The build machine has no device.

## How to update later

1. Ask for a change in the app: **Self-update → By words**.
2. If the change needs code, the app writes a file under `change-requests/`.
3. Open that file in a Code chat. The file has the screen, the request, acceptance checks, the version it was written against, and the rebuild command.
4. The chat edits the source and runs `./build.sh`.
5. Install the new APK. Android shows its own dialog. The app then shows the changelog note for the new version.

After an update, your chats, reminders and settings stay, because the app data is not touched by an install over the old version.
