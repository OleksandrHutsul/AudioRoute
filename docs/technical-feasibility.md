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
