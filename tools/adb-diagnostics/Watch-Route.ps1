param(
    [Parameter(Mandatory)][ValidateSet('Passive','Playback','Recording')][string]$Strategy,
    [ValidateSet('Foreground','Background','Locked','PUBG-Idle','PUBG-Voice','Endurance','Stop','Reconnect')][string]$Scenario='Foreground',
    [string]$Serial, [string]$OutputRoot="$PSScriptRoot/snapshots",
    [string]$Package='com.oleksandrhutsul.audioroute.lab'
)
$ErrorActionPreference='Stop'
$adb=(Get-Command adb -CommandType Application).Source
$target=@()
if ($Serial) { $target=@('-s',$Serial) }
$state=& $adb @target get-state
if ($LASTEXITCODE -or $state -ne 'device') { throw 'Select one authorized device with -Serial' }
$dir=(New-Item -ItemType Directory -Force -Path (Join-Path $OutputRoot "$(Get-Date -Format yyyyMMdd-HHmmss-fff)-$Strategy-$Scenario")).FullName
foreach ($pkg in $Package,'com.tencent.ig') {
    & $adb @target shell pm list packages -U $pkg | Add-Content "$dir/packages.txt" -Encoding UTF8
}
$points=@(2,8,20,65)
if ($Scenario -eq 'Endurance') { $points+=@(300,610) }
# Only read ADB output. The user starts the stream on the phone.
$logArgs=$target+@('logcat','-T','1','-v','threadtime','-s','AS.AudioService:V','AS.AudioDeviceBroker:V','AudioTrack:V','AudioRecord:V','SecFgsManagerController:V','ActivityManager:I','AndroidRuntime:E')
$reader=Start-Process -FilePath $adb -ArgumentList $logArgs -NoNewWindow -RedirectStandardOutput "$dir/logcat.txt" -RedirectStandardError "$dir/logcat-errors.txt" -PassThru
try {
    [void](Read-Host 'Prepare the Start button (or mic confirmation). Press Enter here and immediately tap Start on phone')
    $timer=[Diagnostics.Stopwatch]::StartNew()
    foreach ($point in $points) {
        while ($timer.Elapsed.TotalSeconds -lt $point) { Start-Sleep -Milliseconds 100 }
        $folder=(New-Item -ItemType Directory -Path "$dir/t$point").FullName
        Write-Host "Sampling at $([math]::Round($timer.Elapsed.TotalSeconds,1)) s"
        foreach ($item in 'audio','media.audio_policy','media.audio_flinger','activity') {
            $params=@('shell','dumpsys',$item)
            if ($item -eq 'activity') { $params+=@('services',$Package) }
            $name=@{'audio'='audio';'media.audio_policy'='policy';'media.audio_flinger'='flinger';'activity'='services'}[$item]
            "$(Get-Date -Format o) elapsedMs=$($timer.ElapsedMilliseconds) $item" | Add-Content "$folder/times.txt"
            & $adb @target @params | Set-Content "$folder/$name.txt" -Encoding UTF8
            if ($LASTEXITCODE) { Write-Warning "Missing $item" }
        }
    }
} finally {
    if (!$reader.HasExited) { $reader.Kill(); $reader.WaitForExit() }
    Write-Host 'Logging ended. Stop routing on the phone.'
}
Get-ChildItem $dir -Recurse -Filter '*.txt' | ForEach-Object {
    $file=$_.FullName
    $raw=Get-Content $file -Raw -Encoding UTF8
    if ($raw) { ($raw -replace '(?i)((?:[0-9a-f]{2}|XX):){5}[0-9a-f]{2}','[address]') | Set-Content $file -Encoding UTF8 }
}
Compress-Archive -Path "$dir/*" -DestinationPath "$dir.zip"
Write-Warning 'Private diagnostic data. Review identifiers and activity before sharing.'
Write-Output "$dir.zip"
