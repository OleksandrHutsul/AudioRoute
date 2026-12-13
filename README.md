# AudioRoute · Android 12+

**0.2.0 experimental** · [Changes](CHANGELOG.md) · [Phase 10 testing](docs/phase10-testing.md) · [Timeout analysis](docs/technical-feasibility.md)

Use `./gradlew -Plab assembleDebug` for AudioRoute Lab alongside a differently signed baseline. The normal build retains the original ID. Stop other routing services before starting. Passive is the default. Playback uses a zero PCM communication player. Recording requires explicit microphone approval and continues in the background until stopped or interrupted. Leave the standalone mic test off during timed trials.


Native communication device selector and microphone diagnostic utility. The Samsung baseline confirms different inputs for PUBG and ChatGPT Voice. Whether one app can change the other's input remains unverified.

## Build and install

Use JDK 21, Android SDK Platform 37.0, Build Tools 37.0.0 (also install 36.0.0 if requested by Android Studio), platform-tools and ANDROID_HOME or local.properties. Open the root with Android Studio or use PowerShell in this directory. First build needs Google Maven and Maven Central. Gradle 9.4.1, AGP 9.2.0 and its built-in Kotlin with Compose plugin 2.2.10 are pinned together.

```powershell
.\gradlew.bat clean assembleDebug testDebugUnitTest assembleDebugAndroidTest
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat connectedDebugAndroidTest
```

On Linux/macOS use ./gradlew. For a downloaded APK use adb install -r AudioRoute-debug.apk. Debug keys differ across machines. If Android rejects an update for signature mismatch, keep using builds from one key or uninstall the prior debug app after exporting diagnostics. Uninstall deletes settings. No signing material is included.

## First session

1. Connect the headset through Android. In Devices check for a communication-capable SCO or LE sink. A2DP alone is insufficient.
2. On Home choose Bluetooth and Start. Allow nearby devices and notifications for visible control. Wait for Active. If Android drops mode, review events. Do not confuse selected communication output with recorded input.
3. In Diagnostics choose System first, run the microphone test and allow recording. Speak, check actual input and level, then repeat with a specific input if offered. Stop the test before switching to a voice app.
4. For automatic waiting choose Automatic Bluetooth, optionally select a preferred sink in Settings, and explicitly start. Stop from the notification or Home to release requests.
5. Export reports before closing. Follow [ADB and paired device tests](docs/device-testing.md) to verify other applications.

## Engineering notes

- [Feasibility and baseline evidence](docs/technical-feasibility.md)
- [Session semantics](docs/audio-routing.md)
- [Architecture, permissions, API matrix and roadmap](docs/architecture.md)
- [UI](docs/design-system.md)
- [Known limitations](docs/known-limitations.md)
- [Validation](docs/validation.md)

## Screens · Robolectric API 34, no headset

![Home](docs/screens/Home.png)
![Devices](docs/screens/Devices.png)
![Diagnostics](docs/screens/Diagnostics.png)
![Settings](docs/screens/Settings.png)
