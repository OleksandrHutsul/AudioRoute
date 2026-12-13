# 0.2.0 validation · 13 December 2026

Clean Gradle 9.4.1 build with JDK 21, API 37 and local offline dependency cache. Equivalent tasks on an online developer machine:

    ./gradlew clean -Plab assembleDebug testDebugUnitTest assembleDebugAndroidTest

79 tasks executed successfully. 23 host tests passed, zero failed or skipped. APK v2 signature and 16 KiB zip alignment check passed. Lab APK SHA-256 ca38f0ab9a47755b216d00ba8f6b017536baf28b3ee0e88b40e71b5b239a9277.

Robolectric API 34 simulates platform lifecycle and audio objects. Its stream tests cover startup and release, not physical audio behavior. The Android instrumentation APK compiled but was not run. No Android emulator, connected phone or Bluetooth transport was available. No claim of 60-second persistence, successful screen lock, PUBG capture or audio quality is warranted.

PowerShell parsed Watch-Route.ps1. A local ADB fixture replayed the supplied logs to exercise timing, file capture, address filtering and ZIP generation at 2, 8.1, 20.1 and 65 seconds. These are collector timings, not new device recordings.

## Passing tests
- AndroidHostTest.persistence
- AndroidHostTest.stopDoesNotRestart
- AndroidHostTest.unsupportedRequestStops
- AndroidHostTest.serialization
- AndroidHostTest.renderScreens
- AndroidHostTest.automaticWaitAndRelease
- ModeTest.elapsedStopsAtTermination
- ModeTest.samsungTimelineIsOnlySuspected
- ModeTest.passiveIsDefault
- PersistenceTest.playbackStartsAndClosesIdempotently
- PersistenceTest.failureRetainsRedactedEndpointAndSession
- PersistenceTest.recordingRequiresExplicitConsentEvenWithPermission
- PersistenceTest.captureIsReleasedOnStop
- PersistenceTest.serviceSurvivesActivityStopAndReleasesOnDestroy
- RoutingTest.eventRedaction
- RoutingTest.timeout
- RoutingTest.profiles
- RoutingTest.pendingIsNotVerified
- RoutingTest.override
- RoutingTest.disconnect
- RoutingTest.reconnect
- RoutingTest.permissions
- RoutingTest.cleanupAfterException
