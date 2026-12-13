# AudioRoute 0.3.0 · Android 12+

A native Kotlin and Compose utility for comparing Bluetooth playback and capture routes. Start with [the device protocol](docs/phase11-testing.md) and [access and feasibility](docs/advanced-access.md). No root, internet, account, analytics or game modification.

## Build and install

JDK 21, SDK Platform 37.0, Android Build Tools 37.0.0, platform-tools, ANDROID_HOME or local.properties. Use Google Maven and Maven Central. Gradle 9.4.1 and AGP 9.2.0 are pinned. In PowerShell:

```powershell
.\gradlew.bat clean -Pprotocol assembleDebug testDebugUnitTest assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
.\gradlew.bat -Pprotocol connectedDebugAndroidTest
```

On Linux/macOS use ./gradlew. The supplied APK is com.oleksandrhutsul.audioroute.protocol. This separate package preserves earlier debug installs signed with different keys. Stop older services first. Omit -Pprotocol for the original ID. Use -Plab for the Phase 10 suffix. Different signing keys cannot update the same package in place.

## Scope

Dashboard owns visible Start and Stop controls. Protocol Lab inspects connected peers, requests GATT discovery and runs foreground audio probes. Routing persists endpoint and strategy preferences and contains appearance and logging settings. Diagnostics exports local reports. Voice priority plus Playback-assisted preserves the Phase 10 SCO experiment. Hybrid adds a separate A2DP preference only to the lab's own player. No per-game override or LE unlock is implied. Do not run microphone probes during game trials.

[Architecture](docs/architecture.md) · [Test results](docs/validation.md) · [Limitations](docs/known-limitations.md) · [Mode timeout](docs/technical-feasibility.md) · [Changes](CHANGELOG.md)

## Host-rendered screens without Bluetooth hardware

![Dashboard](docs/screens/Dashboard.png)
![Protocol lab](docs/screens/ProtocolLab.png)
![Routing](docs/screens/Routing.png)
![Diagnostics](docs/screens/Diagnostics.png)
