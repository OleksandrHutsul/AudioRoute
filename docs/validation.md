# Phase 11 validation · 13 December 2026

Clean -Pprotocol build with JDK 21, API 37 and local offline dependency cache. assembleDebug, testDebugUnitTest and assembleDebugAndroidTest succeeded. 79 tasks executed. All 33 host tests passed, zero failures or skips. APK v2 signature and 16 KiB zip alignment verified. SHA-256 2c94a26a7cf15c0635a7c1bdbfd4358af42defadff4fd49147a3cc1c6c9274c3.

Robolectric rendered four screens at API 34. No physical phone or Android emulator was attached. Instrumentation tests compiled only. Neither GATT negotiation, simultaneous stereo and voice nor PUBG compatibility was physically tested in this build.

PowerShell replay with archived data exercised collection, redaction, ZIP and parsing at about 2, 8, 20 and 65 seconds. The fixture combined separate snapshots to test script plumbing. It is not a new experiment. Parsing the original PUBG snapshot independently matched UID 10443 to A2DP output and built-in mic. Live authorized JSON pull remains untested.

## Passing tests
- AndroidHostTest.persistence
- AndroidHostTest.stopDoesNotRestart
- AndroidHostTest.unsupportedRequestStops
- AndroidHostTest.serialization
- AndroidHostTest.renderScreens
- AndroidHostTest.automaticWaitAndRelease
- AndroidHostTest.labReportSeparatesPeerData
- ModeTest.elapsedStopsAtTermination
- ModeTest.samsungTimelineIsOnlySuspected
- ModeTest.passiveIsDefault
- PersistenceTest.playbackStartsAndClosesIdempotently
- PersistenceTest.failureRetainsRedactedEndpointAndSession
- PersistenceTest.recordingRequiresExplicitConsentEvenWithPermission
- PersistenceTest.captureIsReleasedOnStop
- PersistenceTest.serviceSurvivesActivityStopAndReleasesOnDestroy
- ProtocolTest.permissionIsNotLackOfHardware
- ProtocolTest.toneIsolationAndSilentSwitch
- ProtocolTest.leProfileIsNotAnInput
- ProtocolTest.noSilentReplacement
- ProtocolTest.classicMediaCannotCapture
- ProtocolTest.savedProtocolAndStrategy
- ProtocolTest.mismatchNeverMatches
- ProtocolTest.onlyAssignedUuidCounts
- ProtocolTest.hybridRequiresBothRoles
- RoutingTest.eventRedaction
- RoutingTest.timeout
- RoutingTest.profiles
- RoutingTest.pendingIsNotVerified
- RoutingTest.override
- RoutingTest.disconnect
- RoutingTest.reconnect
- RoutingTest.permissions
- RoutingTest.cleanupAfterException
