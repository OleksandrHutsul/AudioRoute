# Physical protocol · Samsung Galaxy S24 FE

Use current Android platform-tools in PATH and PowerShell 7 or Windows PowerShell. Use your own trusted Wi-Fi. In Developer options enable Wireless debugging. Pair with pairing dialog address, then connect to the separate endpoint on the main wireless debugging screen. Ports change. Do not send pairing codes to anyone.

```powershell
cd tools/adb-diagnostics
$phone = Read-Host "IP:connect-port"
$pair = Read-Host "IP:pair-port"
.\Connect-AndroidDevice.ps1 -Endpoint $phone -PairEndpoint $pair
adb -s $phone install -r ..\..\app\build\outputs\apk\debug\app-debug.apk
.\Collect-AudioDiagnostics.ps1 -Serial $phone -Scenario Idle
$a = .\Collect-AudioDiagnostics.ps1 -Serial $phone -Scenario PUBG-Without
# Stop voice, start AudioRoute Bluetooth, resume voice, keep speaking.
$b = .\Collect-AudioDiagnostics.ps1 -Serial $phone -Scenario PUBG-With -Zip
Get-Content "$a/packages.txt"
$gameUid = [int](Read-Host "Current com.tencent.ig UID")
.\Compare-AudioDiagnostics.ps1 -Baseline $a -Experiment $b -TargetUid $gameUid -Json
```

If already paired skip PairEndpoint. For a downloaded APK substitute its path. Keep the game foreground with voice engaged throughout each collection. Stop AudioRoute's own test before both runs. Confirm the package and UID again for B. Global editions and work profiles can differ. The app does not need ADB for normal operation. Disconnect and disable wireless debugging when finished.

## Repeat for Buds4 Pro and Buds FE separately

- [ ] Record model, firmware, Android/One UI, headset firmware, LE setting, game build and audio options. Keep volume, network, location and other connected devices constant.
- [ ] Collect Idle, then AudioRoute-Mic while speaking with System input and again with a listed Bluetooth input. Match actual input and meter. Cover or gently brush near one mic at a time. Stop and confirm Android privacy indicator clears.
- [ ] Collect PUBG-Without then PUBG-With as above, three paired runs including reverse order. Wait 15 seconds after switching before collecting and repeat after 2 minutes. Verify notification and compare mode owner, session times, SCO and active input parent. Return and save JSON before process exit.
- [ ] Only count a switch if the game's active client changes from BUILTIN_MIC to BLUETOOTH_SCO_HEADSET or BLE_HEADSET. Compare source, silencing and remote intelligibility too. If missing, inspect raw Inputs and AudioRecord Clients. A configured port, previous event, AudioRoute client or headset icon proves nothing about PUBG.
- [ ] If unchanged, check if mode dropped without recording, if the communication device changed or another mode owner appeared, and whether the game retained MIC under stable communication policy. Test voice activation before vs after Start. A stable route plus unchanged input is consistent with policy or client preference. Dumps alone may not distinguish them.
- [ ] Repeat ChatGPT-Voice, Discord, Telegram and WhatsApp individually. Start another communication app mid-session and check for interruption without repeated requests.
- [ ] In Automatic, collect Disconnected and Reconnected. Repeat with reconnect off. Stop via notification and check the route returns to system control. Deny each permission, toggle Bluetooth and repeat with screen off.
- [ ] Compare left/right stereo test tones and music clarity, remote listener speech scores and 10 minute dropout counts. Measure end-to-end delay with an external recording of a tap and remote playback, 5 trials per condition. Compare battery change over matched 30 minute trials at fixed brightness and signal. Record thermal state and battery percentage granularity.

|Headset / run|A & B UID/input/source|Mode / owner|SCO or LE|Stereo / voice|Delay / drops|Battery|Result|
|---|---|---|---|---|---|---|---|
|Buds4 Pro|pending paired run|—|—|—|—|—|Unverified|
|Buds FE|pending|—|—|—|—|—|Unverified|

Parser targets common Samsung/AOSP text. Unknown fields require manual inspection. Snapshots are sequential. Raw dumps can contain personal data even after address filtering. Store privately. Share only reviewed excerpts.
