# Phase 10 · communication activity and the six-second reset

## Device evidence

The supplied timeout_test.zip was decoded as UTF-16LE. The following times come from 06_live_logcat.txt on the Galaxy S24 FE, locally reported as running AudioRoute 0.1.0 in the foreground with Buds4 Pro. The report of no game interaction and unrestricted battery use comes from the tester.

|Local time|Observation|
|---|---|
|13:58:12.250|System UI reports foreground service active|
|13:58:12.255|AudioRoute UID 10114 requests mode 3|
|13:58:12.504|AudioService confirms mode 3|
|13:58:12.549|Broker processes the SCO headset request|
|13:58:13.257|Communication callback changes earpiece to SCO|
|13:58:18.260|AudioService reevaluates 3 → 0 with requester android, 6,005 ms after request|
|13:58:18.462|Mode 0 confirmed|
|13:58:18.710|AudioRoute requests NORMAL and clears the device|
|13:58:18.737|System UI reports foreground service inactive|

The service was still foreground when Android began the reset. App cleanup followed by 450 ms. This was an established route, so the baseline five-second initial connection deadline cannot explain the event. The policy snapshot shows Inputs (0). A single snapshot cannot exclude transient clients throughout the six seconds. No evidence in this trace requires a game override.

## AOSP interpretation

In [AudioService](https://android.googlesource.com/platform/frameworks/base/+/master/services/core/java/com/android/server/audio/AudioService.java) inspect CHECK_MODE_FOR_UID_PERIOD_MS (6000), setMode, MSG_CHECK_MODE_FOR_UID and getAudioModeOwnerHandler. A nonprivileged communication request gets a grace period. The delayed check re-evaluates playback and recording activity for the requesting UID. Losing active status can promote another eligible owner or return to Normal. Activity change paths examine voice communication or signalling playback usage and voice communication recording. The delayed check delegates to playback and recording monitors. Exact filtering can differ by code path and build. A game with a different UID does not supply evidence of activity by AudioRoute.

[AudioDeviceBroker](https://android.googlesource.com/platform/frameworks/base/+/0cd20302215515abb58c0d8b3cbe94206486a585/services/core/java/com/android/server/audio/AudioDeviceBroker.java) tracks route-client activity separately and considers mode ownership and active clients. A selected endpoint alone cannot prove ownership. A [foreground service](https://developer.android.com/develop/background-work/services/fgs/service-types) provides execution visibility, not audio priority. Battery exemption does not create playback or recording activity.

**Likely cause:** UID inactivity. Timing and the passive implementation strongly support this. No Samsung internal message ID or complete decision trace proves the exact branch. AOSP reference code is not the shipped Samsung firmware. A reset near six seconds is labelled suspected only. Other possible causes include OEM policy, device changes and competing clients. Same-mode ownership changes can remain invisible.

## Controlled comparison

A uses no stream. B submits PCM16 zeros on a STREAM track with speech content and communication usage, without requesting focus, muting the player or starting capture. Look for its started player, advancing frame counter and stable mode owner together. Neither silence nor the Java play state establishes eligibility. C requests VOICE_COMMUNICATION capture with separate consent and reports silencing. Non-silenced status cannot prove intelligibility. C may disrupt another recorder. Samples are discarded. Keep the separate Diagnostics test off during all three runs.

The service declares specialUse for visible route monitoring on API 34+, adding mediaPlayback for B or microphone for C. These service types do not guarantee policy eligibility or store approval. The service does not continuously reassert mode. If Android rejects all strategies, preserve the trace and report the limitation. No 60-second run of this new build is claimed.

# Feasibility before implementation

## Evidence from Galaxy S24 FE
Decoded diagnostics.zip and voice_test.zip as UTF-16LE. In each media.audio_policy Inputs block followed the active AudioRecord client to its parent device. Matched uid to package via audio player entries and checked actual mode and broker SCO fields, ignoring historical transitions.

|Scenario|Client / session|Input / client PCM|Source|Mode / SCO|
|---|---|---|---|---|
|02 PUBG com.tencent.ig|10443 / 29857|bottom built-in mic, 16 kHz mono|MIC|NORMAL / inactive|
|03 ChatGPT com.openai.chatgpt|10367 / 29913|Bluetooth SCO headset, 48 kHz mono|VOICE_COMMUNICATION|IN_COMMUNICATION / active internal|

The active communication device field reports bt_a2dp in PUBG and bt_sco_hs in Voice. Multiple outputs coexist. Client PCM does not establish radio codec, bandwidth or stereo. Snapshots are sequential and do not establish causality. No AudioRoute intervention appears in this evidence.

## What is controllable?
1. Supported on API 31+: [AudioManager](https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)) accepts a listed sink and selects a matching source by policy. Check the boolean, then observe communicationDevice and its listener. AudioDeviceCallback tracks topology. MODE_IN_COMMUNICATION requests communication policy. Mode owner has priority. Same-mode ownership changes can be invisible.
2. Experimental: the request can outlive an activity while its process lives. A user-started [specialUse service](https://developer.android.com/develop/background-work/services/fgs/service-types#special-use) makes observation visible. Store approval is separate. OEM process management and inactive communication clients can end effective routing.
3. No public per-UID override. Another client may inherit policy or pick a different source. [AudioRouting](https://developer.android.com/reference/android/media/AudioRouting) preferences apply to our recorder. Only read routedDevice during active capture. [Capture arbitration](https://developer.android.com/media/platform/sharing-audio-input) can silence ordinary clients. Recording callbacks and AudioRecordingConfiguration may expose changes or sanitized data. AudioPlaybackConfiguration is not authoritative evidence of another UID's input. Privileged policy controls and unrestricted client identity are outside scope.
4. No recorder required to submit a request. Sustained selection without communication activity remains unverified. Never keep a recorder alive to gain priority.
5. Detect visible device/mode divergence, not its author. Stop on conflict.
6. Clear our device request and drop our mode request via NORMAL. Never force a stale previous device or another owner's mode. Android re-arbitrates.
7. Classic A2DP is playback. Duplex HFP/SCO may reduce stereo fidelity and change latency. No guaranteed combination. Avoid deprecated startBluetoothSco and SCO flags.
8. [LE Audio](https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-recording) can support higher quality duplex. Require a listed BLE headset and check actual capture. BluetoothManager adapter profile states (Headset, A2DP, LE Audio) indicate connections, not an active stream. [Samsung Separate app sound](https://www.samsung.com/de/support/mobile-devices/separater-ton-und-toneinstellungen/) addresses media playback. One UI routing, firmware, game settings and power management require device testing.
