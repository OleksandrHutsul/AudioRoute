param(
    [Parameter(Mandatory)]
    [ValidateSet('Idle','PUBG-Without','PUBG-With','ChatGPT-Voice','AudioRoute-Mic','Disconnected','Reconnected','Discord','Telegram','WhatsApp')]
    [string]$Scenario,
    [string]$Serial, [string]$OutputRoot = "$PSScriptRoot/snapshots", [switch]$Zip
)
$ErrorActionPreference = 'Stop'
$target = @()
if ($Serial) { $target = @('-s',$Serial) }
$state = adb @target get-state
if ($LASTEXITCODE -or $state -ne 'device') { throw 'Select one authorized device with -Serial' }
$dir = New-Item -ItemType Directory -Path (Join-Path $OutputRoot "$(Get-Date -Format yyyyMMdd-HHmmss-fff)-$Scenario") -Force
$services = [ordered]@{ policy='media.audio_policy'; audio='audio'; flinger='media.audio_flinger'; bluetooth='bluetooth_manager' }
foreach ($name in $services.Keys) {
    $time = Get-Date -Format o
    $data = adb @target shell dumpsys $services[$name]
    $code = $LASTEXITCODE
    "$time $name exit=$code" | Add-Content "$dir/times.txt"
    if ($code -or !$data) { Write-Warning "Unavailable dump $name"; continue }
    $data -replace '(?i)([a-f0-9]{2}:){5}[a-f0-9]{2}','[address]' | Set-Content "$dir/$name.txt" -Encoding UTF8
}
foreach ($package in 'com.tencent.ig','com.openai.chatgpt','com.oleksandrhutsul.audioroute','com.discord','org.telegram.messenger','com.whatsapp') {
    adb @target shell pm list packages -U $package | Add-Content "$dir/packages.txt" -Encoding UTF8
}
Write-Warning 'Raw dumps may contain names, app activity and identifiers. Keep private.'
if ($Zip) { Compress-Archive -Path "$dir/*" -DestinationPath "$dir.zip" }
$dir.FullName
