# Architecture and API matrix

One Android application module. App owns a main-thread Engine so a service and a recreated Activity observe the same StateFlow. Device callbacks coalesce into snapshots. The mode and communication listeners operate for the process lifetime, including idle diagnostics. No background worker starts a route. DataStore persists preferences. The event ring is memory-only (25/100/250), so process death removes history. No database or network.

RouteService is unexported, started from a visible action, non-sticky and ends on Stop, loss or override except explicit automatic waiting. Notification updates exclude headset names. The activity owns microphone test visibility. Mic uses nonblocking PCM reads on IO, reports to main and cancels on screen disposal or Activity stop. Android's silenced state suppresses verification. Report uses one state snapshot. Export is via document provider or explicit share/copy. Users control the destination, which may include third-party providers.

|API|Behavior|
|---|---|
|31–32|Minimum Android 12. Public communication device API, SCO and BLE port classification, ongoing service.|
|33|POST_NOTIFICATIONS requested for routing. Adapter LE profile query enabled.|
|34–36|specialUse type and matching permission. No microphone foreground service.|
|37|Compile and target Android 17. Start only from foreground user action. Hardware and OEM behavior pending.|

## Permissions

- MODIFY_AUDIO_SETTINGS allows mode and communication selection.
- BLUETOOTH_CONNECT gates Bluetooth session and adapter profile diagnostics. No scans, location or pairing requests.
- RECORD_AUDIO is only requested for the test. Android privacy switches and capture priority still apply.
- FOREGROUND_SERVICE and FOREGROUND_SERVICE_SPECIAL_USE describe visible route monitoring. POST_NOTIFICATIONS is an app requirement on 33+ so users have access to Stop. Android can permit FGS startup without notification permission. Store submission requires independent review of special use.
- No internet, broad package visibility, storage permissions or accessibility service.

## Development roadmap

Verify the paired PUBG trials before changing routing strategy. Exercise manufacturer interruption paths and API 31–37. Review foreground service declaration before store distribution. Add accessibility and translation tests, then evaluate explicit opt-in replay and richer LE telemetry only where exposed.
