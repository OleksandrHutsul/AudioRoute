# Architecture and API matrix

One Android application module. App owns a main-thread Engine so a service and a recreated Activity observe the same StateFlow. Device callbacks coalesce into snapshots. The mode and communication listeners operate for the process lifetime, including idle diagnostics. No background worker starts a route. DataStore persists preferences. The event ring is memory-only (25/100/250), so process death removes history. No database or network.

RouteService is unexported, started from a visible action, non-sticky and ends on Stop, loss or override except explicit automatic waiting. Notification updates exclude headset names. The activity owns microphone test visibility. Mic uses nonblocking PCM reads on IO, reports to main and cancels on screen disposal or Activity stop. Android's silenced state suppresses verification. Report uses one state snapshot. Export is via document provider or explicit share/copy. Users control the destination, which may include third-party providers.

|API|Behavior|
|---|---|
|31–32|Minimum Android 12. Public communication device API, SCO and BLE port classification, ongoing service.|
|33|POST_NOTIFICATIONS requested for routing. Adapter LE profile query enabled.|
|34–36|specialUse type and matching permission. Playback adds mediaPlayback. Explicit capture adds microphone.|
|37|Compile and target Android 17. Start only from foreground user action. Hardware and OEM behavior pending.|

## Permissions

- MODIFY_AUDIO_SETTINGS allows mode and communication selection.
- BLUETOOTH_CONNECT gates Bluetooth session and adapter profile diagnostics. No scans, location or pairing requests.
- RECORD_AUDIO is requested for the foreground test or explicitly confirmed recording assistance. Android privacy switches and capture priority still apply.
- FOREGROUND_SERVICE_MEDIA_PLAYBACK and FOREGROUND_SERVICE_MICROPHONE apply to the corresponding optional service stream. On API 31–33 only the matching standard type is passed for the assisted strategies. Passive uses no type there.
- FOREGROUND_SERVICE and FOREGROUND_SERVICE_SPECIAL_USE describe visible route monitoring. POST_NOTIFICATIONS is an app requirement on 33+ so users have access to Stop. Android can permit FGS startup without notification permission. Store submission requires independent review of special use.
- No internet, broad package visibility, storage permissions or accessibility service.

## Development roadmap

Verify the paired PUBG trials before changing routing strategy. Exercise manufacturer interruption paths and API 31–37. Review foreground service declaration before store distribution. Add accessibility and translation tests, then evaluate explicit opt-in replay and richer LE telemetry only where exposed.

SessionStream is created by RouteService. The engine borrows it only for the current routing session and clears its reference during finish. Stream transfers run on IO and synchronize with release. Mode requests, state publication and observations run on main. The one-second heartbeat observes selection and elapsed time. It never renews an established mode. Stop on service teardown is idempotent. Hard process death cannot guarantee a final event. The separate Mic test is independent of route assistance and can affect the experiment, so leave it off.

## Phase 11

BluetoothCapabilityScanner opens public profile proxies on resume and closes them on stop. Adapter support, cached service UUIDs, requested GATT results and port inventory are separate. A monotonically increasing request token rejects stale callbacks. No scans, writes or profile enable operations. Temporary address correlation stays local. Manual peer presets are keyed by display name in private DataStore. Same-name devices can collide.

Protocols.kt resolves an explicit route plan from persisted keys and current ports. Missing or ambiguous explicit matches remain unverified. SCO and BLE requests are type-filtered again by Engine. Service-owned SessionStream is separate from foreground-only AudioQualityTestEngine. The latter uses bounded nonblocking PCM transfers, reads actual device IDs, checks silence and progress and drops its RAM clip on exit. Its switch test explicitly changes its own player preference only. The optional read-only shell layer is isolated in tools/adb-diagnostics. It has no app-side elevated service.
