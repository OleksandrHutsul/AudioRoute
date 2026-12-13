# AudioRoute Lab 0.2.0 · Galaxy S24 FE and Buds4 Pro

Install AudioRoute-Lab-0.2.0.apk alongside 0.1.0. Stop the older service first. Lab uses com.oleksandrhutsul.audioroute.lab with its own UID. Connect one headset. Leave the Diagnostics mic test OFF, even for Passive. Set logging to All and history to 250. Grant Nearby devices and Notifications before timing the trial. A preliminary session for permission setup is fine. Stop it and clear history.

## First paired trial

1. On Home select Bluetooth communication and Passive. Open PowerShell in the extracted ADB scripts directory with adb on PATH. With wireless debugging already connected, check adb devices -l. Add -Serial IP:PORT if necessary.
2. Run the command below. At the prompt press Enter and immediately tap Start on the phone. Keep Home visible. Wait until collection ends even if the route drops. Stop routing and export JSON from Diagnostics before closing the app.
3. Repeat with Playback-assisted and the second command. Do not run both scripts at once. For Recording-assisted prepare the microphone confirmation first and accept it only when ready. It can affect other apps even while locked. Stop via the notification.

```powershell
.\Watch-Route.ps1 -Strategy Passive
.\Watch-Route.ps1 -Strategy Playback
.\Watch-Route.ps1 -Strategy Recording
```

The script labels evidence only. Select the corresponding strategy yourself. It starts filtered logcat before the prompt, then collects audio, audio policy, audio flinger and service snapshots at approximate offsets 2, 8, 20 and 65 seconds. Use times.txt and the actual mode request in logcat for alignment. Slow ADB can delay snapshots. Do not rely on the folder name as a timestamp. The script does not clear logcat, start audio, or stop the app. Review sensitive package and device information before sharing. For Windows use PowerShell 7 if available.

## Physical matrix

Repeat all rows with each strategy, three runs per condition. Every pending entry requires real hardware. Use -Scenario with the listed name and the matching -Strategy. Keep the same firmware, volume, game settings, headset, battery policy and network across runs.

|Scenario|Action and evidence|Passive|Playback|Recording|
|---|---|---|---|---|
|Foreground|Stay on Home for at least 60 s|Pending|Pending|Pending|
|Background|Press Home immediately after selection, wait 60 s|Pending|Pending|Pending|
|Locked|Lock after selection for 60 s, verify notification Stop|Pending|Pending|Pending|
|PUBG-Idle|Open game without chat after selection|Pending|Pending|Pending|
|PUBG-Voice|Activate chat, speak during snapshots, verify remote voice|Pending|Pending|Pending|
|Endurance|Adds samples at 300 and 610 s. Check every transition|Pending|Pending|Pending|
|Stop|Stop at 10 s via notification, repeat via UI. Inspect release|Pending|Pending|Pending|
|Reconnect|Use Automatic, disconnect at 10 s and reconnect at 25 s. Repeat with retry disabled|Pending|Pending|Pending|

Check that the client UID owns mode 3, communication selection remains SCO or BLE and the route has no gaps for at least 60 s after selection. The app clock includes waiting. For B compare session ID, USAGE_VOICE_COMMUNICATION, started state, frame advancement and underruns with the mode at 8 and 65 s. For C check the active client, capture device and silenced flag. If the owner changed while mode remained 3, record it as lost. No continuous evidence means inconclusive. Compare the independent logcat and JSON timelines.

Collect a separate game baseline without either AudioRoute service via Collect-AudioDiagnostics.ps1 -Scenario PUBG-Without. Look up the current game UID in packages.txt. Compare the active UID under the parent Inputs device in policy.txt. For example, with baseline and experiment directories assigned to $a and $b and the current game UID in $gameUid, run:

```powershell
.\Compare-AudioDiagnostics.ps1 -Baseline $a -Experiment "$b/t65" -TargetUid $gameUid -Json
```

Only the game's active client switching to AUDIO_DEVICE_IN_BLUETOOTH_SCO_HEADSET or AUDIO_DEVICE_IN_BLE_HEADSET counts. Verify intelligibility with a consenting listener. Stop C if game chat is silenced. Unknown, inactive or missing samples are inconclusive. Follow device-testing.md for matched stereo, quality, latency, microphone contention, battery, competing application and Buds FE trials. Record failures as well as successes.
