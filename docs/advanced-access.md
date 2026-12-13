# Phase 11 · transport feasibility and access

## Evidence ledger

- Owner reports a working Playback-assisted SCO microphone in PUBG and degraded game sound. This is the motivation for the experiment. No paired Phase 11 capture is available.
- Parsed the prior 02_pubg policy dump. The active UID 10443 playback session 29833 belonged to an A2DP output with client PCM16, 48 kHz, mask 0x3. Recording session 29857 belonged to BUILTIN_MIC with client PCM16 at 16 kHz, mask 0x10, MIC. The associated Bluetooth dump listed SSC configurations and active LE group -1. The 06_bluetooth timeout snapshot also listed SSC 48 kHz, 24-bit, STEREO configurations and group -1. Multiple entries can describe different devices. A configured codec is not proof of game transport or airborne stereo during voice.
- The supplied DeviceConfig write failed with SecurityException. No change was observed. No commands were run against the phone for Phase 11. No evidence proves the hardware inherently incapable of duplex LE.
- Android can select an existing communication sink and policy supplies its input. AudioTrack and AudioRecord preferences apply to the calling app's objects. There is no public call to attach these objects to PUBG, force an arbitrary Bluetooth profile policy, activate an LE group or stop Samsung from suspending A2DP during SCO. A preferred port can be rejected or replaced by audio policy. The lab checks actual device IDs, reports mismatch and stops. A brief transition can occur before detection.
- The best candidate for a single high-quality duplex transport is an exposed LE headset supporting the necessary concurrent configurations. Even a connected LE profile or LC3 does not guarantee stereo with a live microphone. Hybrid can work only if the stack schedules both Classic transports and Android policy keeps the requested media output. AudioRoute can probe that on its own streams. PUBG must be verified separately.

## Android 17 reference code vs Samsung configuration

Reviewed [Android 17 PhonePolicy](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android17-release/android/app/src/com/android/bluetooth/btservice/PhonePolicy.java) and [LE feature definitions](https://android.googlesource.com/platform/packages/modules/Bluetooth/+/refs/heads/android17-release/flags/leaudio.aconfig). These identify reference behavior. Samsung's exact Bluetooth Mainline build, resources, controller firmware and pairing database can differ.

|Reported signal|Meaning and limit|
|---|---|
|bluetooth.profile.bap.unicast.client.enabled=true|Local BAP client profile configuration. It supplies no remote capability, connection policy or active CIS evidence.|
|le_audio_enabled_by_default=false|A reported Bluetooth configuration key. The reviewed PhonePolicy initializes its default from ro.bluetooth.leaudio.le_audio_connection_by_default. A direct link between the reported DeviceConfig key and the Samsung implementation is unverified.|
|leaudio_game_detector=true|Enables a game-detection code path. Does not grant PUBG a new input or enable an LE connection.|
|le_audio_use_highest_sample_rate_for_mic=true|Prefers the highest available LE microphone rate under the applicable configuration. It cannot change a Classic SCO route into LE.|
|leaudio_allowlist_refactor=true|Reworks allowlist capacity. It says nothing about whether a particular headset is approved.|
|leaudio_codec_id_support=true|Extends codec identification including vendor IDs where accessible. It does not grant system Bluetooth privileges or reveal the current game codec.|
|leaudio_config_profile_enabling=false|The revised profile configuration path is off. This is not a global ban on LE Audio.|
|leaudio_dev_options_respect_profile_sysprops=false|Controls how developer options account for profile properties. It neither supplies those options on One UI nor proves profile eligibility.|

Reference PhonePolicy evaluates an available LE service, a matching remote UUID, a non-forbidden connection policy, default or dual-mode conditions, and allowlist or special-device eligibility. Pairing/policy and later route selection are separate stages. A software update can change these decisions. A cached UUID list may be incomplete. A requested GATT discovery can also reuse the system cache.

## Access matrix

All ordinary app operations target Android 12+ with no root or ADB unless specified. Policy effects and menu availability on One UI must be tested on the actual build.

|Mechanism|Prerequisites and scope|Transport effect, reversal and risks|
|---|---|---|
|Public audio APIs|API 31+, MODIFY_AUDIO_SETTINGS. Own recording additionally needs RECORD_AUDIO. Communication experiments use user-started foreground types.|Select listed sinks only. Communication can change global policy, degrade media and affect calls. Stop clears our requests. Per-stream preferences end on release.|
|Public profile inspector|Nearby devices / BLUETOOTH_CONNECT, API 31+ for this app. LE profile, adapter and broadcast queries from 33.|Read-only. A2DP playing and Headset audio connection are profile signals. An LE group ID is membership, not active group. Closing releases proxies.|
|GATT request|API 31+, BLUETOOTH_CONNECT, user-selected connected peer. No scan or writes.|May briefly wake/connect LE or fail with a Classic address. Disconnect/close on completion, timeout or Activity stop. ASCS/PACS are BAP evidence. CSIS is coordinated-set evidence. TMAS/GMAS indicate service presence only. BASS does not establish Auracast reception.|
|Paired-device details / Samsung settings|User action, supported headset, firmware and OEM menu. LE Audio controls generally require an LE-enabled Android 13+ implementation.|A real LE switch, if present, can change the device profile and reconnect it. Restore the original choice to revert. Absence of the switch is inconclusive. Separate app sound controls playback and cannot force a game microphone.|
|Developer options|User enables settings. Standard codec choices depend on Android build and active A2DP. LE controls depend on firmware.|A2DP codec options may renegotiate or reset on reconnect. An exposed LE setting may change global availability. Record and restore original settings. No hidden or forced switches.|
|Re-pair / module updates|User-owned phone and headset, supported firmware. Bluetooth Mainline and OEM policies can change independently.|Re-pairing may refresh service evidence and reset device preferences. It does not ensure admission. Updates may be irreversible. Neither is automated.|
|ADB-assisted diagnostics|Developer authorization on API 31+, USB or wireless. Shell visibility varies.|Read-only dumpsys audio, media.audio_policy, media.audio_flinger, bluetooth_manager, filtered logcat, package UID and explicit report pull. No transport change. Revoke debugging authorization and remove private archives when finished.|
|DeviceConfig and system properties|Shell writes depend on per-flag allowlists. Read-only boot properties cannot be set by an ordinary app.|Observed write refused. No supported rollback is needed for a rejected write. No mutation implemented.|
|Privileged Bluetooth APIs|Platform-signed or otherwise privileged system components, version-dependent. BLUETOOTH_PRIVILEGED is not an ordinary runtime grant.|May manage policies or reveal codecs on eligible system builds. Persisted connections can change system-wide. No access requested.|
|Shizuku|Optional external service, normally shell via ADB or wireless debugging. No root needed for shell mode.|Shell restrictions remain. No verified additional operation that warrants embedding it. No integration, elevated service, protected setting or hidden API dependency.|

## What to trust

[BluetoothAdapter](https://developer.android.com/reference/android/bluetooth/BluetoothAdapter) exposes adapter support. [BluetoothLeAudio](https://developer.android.com/reference/android/bluetooth/BluetoothLeAudio) exposes connected groups subject to permissions. [BluetoothA2dp](https://developer.android.com/reference/android/bluetooth/BluetoothA2dp) distinguishes playing state from the privileged local codec inventory. [AudioRouting](https://developer.android.com/reference/android/media/AudioRouting) reports the calling stream's route while active. [Shizuku](https://shizuku.rikka.app/guide/setup/) documents shell limitations.

HFP/HSP can share Android's Headset profile. SCO vs eSCO, mSBC, LC3-SWB, LC3, Samsung SSC, AAC and SBC cannot be inferred from that profile, from a PCM rate, or from a USB/Bluetooth name. Inspect timestamped profile dumps and correlate the active device and UID before drawing conclusions. Broadcast is a separate one-to-many use case, not a duplex game-chat microphone.
