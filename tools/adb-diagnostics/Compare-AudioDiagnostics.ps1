param([Parameter(Mandatory)][string]$Baseline,[Parameter(Mandatory)][string]$Experiment,[int]$TargetUid=0,[switch]$Json)
$ErrorActionPreference = 'Stop'
function Read-Snapshot([string]$Path) {
    $mode = $sco = $comm = $le = 'Unknown'
    $device = $null
    $records = @()
    $record = $null
    if (Test-Path "$Path/audio.txt") {
        foreach ($line in Get-Content "$Path/audio.txt") {
            if ($line -match '^\s*-?\s*Actual mode\s*[:=]\s*(MODE_\w+)') { $mode=$Matches[1] }
            if ($line -match '^\s*mScoAudioState\s*[:=]\s*(\w+)') { $sco=$Matches[1] }
            if ($line -match '^\s*(?:Active communication device|mActiveCommunicationDevice|mCommunicationDevice|Communication device)\s*[:=]\s*(.*)') {
                $value=$Matches[1]
                if ($value -match 'type:\s*([a-z0-9_]+)') { $comm=$Matches[1] }
                elseif ($value -match '^(null|AUDIO_DEVICE_OUT_\w+)$') { $comm=$value }
            }
            if ($line -match '^\s*m(?:Bluetooth)?LeAudioEnabled\s*[:=]\s*(true|false)') { $le=$Matches[1] }
        }
    }
    $inputs=$false
    $clients=$false
    if (Test-Path "$Path/policy.txt") {
        foreach ($line in Get-Content "$Path/policy.txt") {
            if ($line -match '^\s*Inputs\s*\(') { $inputs=$true; continue }
            if (!$inputs) {continue}
            if ($line -match '^\s*\d+\. Port ID:.*I/O handle:') { $device=$null; $record=$null; $clients=$false }
            if ($line -match '^\s*Devices:\s*\{?(AUDIO_DEVICE_IN_\w+)') { $device=$Matches[1] }
            if ($line -match 'AudioRecord Clients') { $clients=$true; continue }
            if (!$clients) { continue }
            if ($line -match 'Session ID:') {
                $record=$null
                if ($line -match 'Session ID:\s*(\d+).*?uid[: ]+\s*(\d+).*?State:\s*Active\b') {
                    if ($TargetUid -and [int]$Matches[2] -ne $TargetUid) {continue}
                    $record=[pscustomobject]@{Session=$Matches[1];Uid=$Matches[2];Device=$device;Source='Unknown'}
                    $records+=$record
                }
            } elseif ($record -and $line -match 'Source:\s*(AUDIO_SOURCE_\w+)') {
                $record.Source=$Matches[1]
                $record=$null
            }
        }
    }
    [pscustomobject]@{Scenario=(Split-Path $Path -Leaf);Mode=$mode;SCO=$sco;Communication=$comm;LEEnabled=$le;Active=$records}
}
$results=@((Read-Snapshot $Baseline),(Read-Snapshot $Experiment))
if ($Json) { $results | ConvertTo-Json -Depth 6 }
else {
    foreach ($r in $results) {
        $r | Format-List Scenario,Mode,SCO,Communication,LEEnabled
        if ($r.Active.Count) { $r.Active | Format-Table -AutoSize } else { 'No matching active client parsed. Inspect raw policy manually.' }
    }
}
