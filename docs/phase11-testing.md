# Stereo gaming + headset microphone · device protocol

## Start with one headset

Install AudioRoute-Protocol-0.3.0.apk. Stop all previous routing notifications, including Lab. Connect only Buds4 Pro to the S24 FE. Set a low playback volume. Allow Nearby devices and Notifications. Leave the standalone Diagnostics mic test off. Choose All events and 250 entries under Routing. Use a separate export per trial. Do not mix the application's own microphone capture with game voice.

1. In Protocol Lab refresh capabilities, select the connected peer and inspect its cached UUIDs. Tap Discover GATT services. Note the result after at most 15 s. Android may use cached GATT data. Matching by address may fail for LE groups or private addresses. In that case explicitly choose audio ports. The service inspector peer is separate from route selection.
2. Open the protocol matrix. A BLE headset output and input, a listed LE communication sink, profile connection and membership are distinct evidence. If an input appears only after session start, recheck it then. A disabled or missing port cannot be manufactured with an in-app switch.
3. Choose High fidelity and the A2DP output. Run Left, Right, Alternate L/R and Sweep individually. Confirm what you hear. Switch output is a four-second silent transition to a second selected output, followed by release. The 60-second monitor uses silence. Lab tests stop on navigation or Activity stop. Keep the screen on.
4. Choose Voice priority, select the SCO sink and set Playback-assisted. Start on Dashboard. Observe mode, selected sink and own output. Verify the mode for 65 seconds. Return to Protocol Lab and run Record & replay with consent. It records three seconds into RAM and plays once. Do not use it around private speech.
5. Stop routing. Choose Hybrid and verify A2DP output and SCO sink. Start Playback-assisted on Dashboard. Go to Protocol Lab and inspect the SCO input. Run Stereo + microphone. Check both actual endpoints throughout the ten seconds. Record audible L/R separation, interruptions and underruns. Missing A2DP after activating SCO or Android changing to SCO output is a negative hybrid finding. The app does not force a second protocol.
6. Stop and repeat using LE Audio if exposed. Test BLE output alone first, then start LE communication with Playback-assisted and repeat the duplex test. If unavailable, capture the discovery result and Bluetooth dump. Check paired device settings for an OEM-supported LE switch. Restore the original setting after testing. No DeviceConfig writes.
7. For independent ports choose Custom, set lab output and input, then set the communication request separately under Routing. Device-name presets are local and manually recalled. The default configuration persists across runs. Selecting another protocol resets its route preferences. Ambiguous names require a unique endpoint.

## Game trial

Use current platform-tools and PowerShell, with authorized wireless or USB ADB. Run commands in the scripts folder. Add -Serial IP:PORT for multiple devices. Grant permissions before starting timed collection. For a build without -Pprotocol supply the installed package via -Package.

- Baseline with no routing and PUBG voice enabled. Keep speaking while collecting. Read the current com.tencent.ig UID from packages.txt.
- For each eligible configuration, start a clean session, run the lab checks separately and end any mic probe. For the timed game run use the watcher, then immediately enable the chosen Dashboard session at its prompt. Switch to PUBG and enable voice chat. Keep voice engaged for the late snapshots. Include a separate run without voice. Repeat with the order reversed and one 610 s run.
- With -IncludeReport, after logging stops use Diagnostics → Save JSON, save Download/AudioRoute-phase11.json, explicitly replacing the previous test file. Press Enter to add it. Check timestamps to exclude stale reports. On denied pull, transfer the JSON manually. Share only reviewed excerpts. Dumps may contain private identifiers, app activity or device names.

```powershell
adb devices -l
$a = .\Collect-AudioDiagnostics.ps1 -Scenario PUBG-Without
Get-Content "$a/packages.txt"
$uidGame = [int](Read-Host "Current PUBG UID")
.\Read-GameRoutes.ps1 -Path $a -TargetUid $uidGame
.\Watch-Route.ps1 -Strategy Playback -Scenario PUBG-Voice -IncludeReport
```

The watcher produces audio, media.audio_policy, media.audio_flinger, bluetooth_manager, service data, UID mapping and filtered logcat. Inspect t65/game.json and earlier snapshots. Android text varies. If parsing fails, correlate active AudioTrack and AudioRecord client UIDs with parent Devices manually. An empty list means no parsed proof. For a different game use its own UID with Read-GameRoutes.ps1.

Success requires the game's active Bluetooth SCO or BLE input **and** simultaneous A2DP or suitable BLE output, actual stereo separation and intelligible remote speech, sustained while AudioRoute is in the background. PCM mask 0x3 and codec configuration alone cannot establish that. Check start/end timestamps, compare speaker latency with external synchronized recordings and battery under matched conditions. Repeat each case on both headsets, keeping firmware and volume recorded.

|S24 FE case|Buds4 Pro|Buds FE|
|---|---|---|
|A2DP reference and no-route PUBG|Prior dump available, rerun pending|Pending|
|Playback-assisted SCO|Owner reports mic works with degraded playback on 0.2.0, regression pending|Pending|
|GATT, LE profile and BLE route|Prior active group -1, new inspection pending|Pending|
|LE activation and duplex|Pending if available|Pending if available|
|Hybrid, stereo, mic, quality and latency|Pending|Pending|
|PUBG foreground, minimized, lock, interruption, reconnect and endurance|Pending|Pending|
