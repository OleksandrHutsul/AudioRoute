# Validation · 2026-12-13

- Linux JDK 21, SDK 37.0, Gradle 9.4.1. Dependencies fetched through a temporary local cache of Google Maven and Maven Central. Standard upstream repositories in the source distribution. No proxy required on a normal Android Studio installation.
- Clean debug and Android test builds succeeded. After UI refinements reran assembleDebug, testDebugUnitTest and assembleDebugAndroidTest. 15 passed, zero failed, zero skipped.
- APK Signature Scheme v2 verified with apksigner. zipalign -c -P 16 4 succeeded. Debug APK SHA-256 415bdcd29db65034423c3982de0099f68a77a944b0e55e7ff60c84d1eace7156.
- PowerShell 7 parsed all three scripts. Compare reproduced both active clients and corresponding communication device types from supplied UTF-16 snapshots. Live pairing and collection require a phone.
- Screenshots are native graphics Robolectric API 34 renders of the app without connected hardware. They do not establish device behavior. No Android emulator or phone was available. Instrumentation APK was built but not executed. No device performance, service longevity or physical audio conclusions can be drawn.

## Passed tests
- AndroidHostTest.persistence
- AndroidHostTest.stopDoesNotRestart
- AndroidHostTest.unsupportedRequestStops
- AndroidHostTest.serialization
- AndroidHostTest.renderScreens
- AndroidHostTest.automaticWaitAndRelease
- RoutingTest.eventRedaction
- RoutingTest.timeout
- RoutingTest.profiles
- RoutingTest.pendingIsNotVerified
- RoutingTest.override
- RoutingTest.disconnect
- RoutingTest.reconnect
- RoutingTest.permissions
- RoutingTest.cleanupAfterException
