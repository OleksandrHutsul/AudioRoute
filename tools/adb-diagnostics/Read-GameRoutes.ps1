param([Parameter(Mandatory)][string]$Path,[Parameter(Mandatory)][int]$TargetUid)
$ErrorActionPreference='Stop'
$rows=@()
$section=''
$clients=$false
$ports=@()
$row=$null
foreach ($line in Get-Content -LiteralPath "$Path/policy.txt") {
    if ($line -match '^\s*(Outputs|Inputs)\s*\(') {
        $section=$Matches[1]; $clients=$false; $ports=@(); $row=$null
    }
    if ($line -match '^\s*\d+\. Port ID:.*I/O handle:') { $clients=$false; $ports=@(); $row=$null }
    if ($line -match '^\s*Devices:') {
        $ports=@([regex]::Matches($line,'AUDIO_DEVICE_(IN|OUT)_\w+') | ForEach-Object { $_.Value })
    }
    if ($line -match '^\s*-?\s*Audio(Track|Record) Clients') {
        $clients=($section -eq 'Outputs' -and $Matches[1] -eq 'Track') -or ($section -eq 'Inputs' -and $Matches[1] -eq 'Record')
        continue
    }
    if (!$clients) { continue }
    if ($line -match 'Session ID:') {
        $row=$null
        if ($line -match '^\s*\d+\. Port ID:.*Session ID:\s*(\d+).*?uid[: ]+\s*(\d+).*?State:\s*Active\b' -and [int]$Matches[2] -eq $TargetUid) {
            $row=[pscustomobject]@{Direction=$section;Session=$Matches[1];Uid=$TargetUid;ParentDevices=$ports;ClientPCM='Unknown';Attributes='Unknown'}
            $rows+=$row
        }
    } elseif ($row -and $line -match '^\s*(AUDIO_FORMAT_\w+;\s*\d+;\s*Channel mask:\s*0x[0-9a-f]+)') {
        $row.ClientPCM=$Matches[1]
    } elseif ($row -and $line -match 'Usage:\s*(AUDIO_USAGE_\w+) Source:\s*(AUDIO_SOURCE_\w+)') {
        $row.Attributes="$($Matches[1]) $($Matches[2])"
        $row=$null
    }
}
$codec=@()
$groups=@()
if (Test-Path "$Path/bluetooth.txt") {
    foreach ($line in Get-Content "$Path/bluetooth.txt") {
        if ($line -match '^\s*mCodecConfig:.*?codecName:([\w-]+)') { $codec+=$Matches[1] }
        if ($line -match '^\s*Active group \(gID\):\s*(-?\d+)') { $groups+=[int]$Matches[1] }
    }
}
[pscustomobject]@{Uid=$TargetUid;ParsedActiveClients=$rows;CodecConfigurations=$codec;ReportedActiveGroupIds=$groups;Caveat='Missing evidence is unknown. Codec entries may include other devices. Client PCM does not establish stereo over the air.'} | ConvertTo-Json -Depth 6
