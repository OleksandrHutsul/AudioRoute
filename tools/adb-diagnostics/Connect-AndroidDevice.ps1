param([Parameter(Mandatory)][string]$Endpoint, [string]$PairEndpoint)
$ErrorActionPreference = 'Stop'
if ($PairEndpoint) {
    adb pair $PairEndpoint
    if ($LASTEXITCODE) { throw 'Pairing failed' }
}
adb connect $Endpoint
if ($LASTEXITCODE) { throw 'Connection failed' }
$state = adb -s $Endpoint get-state
if ($LASTEXITCODE -or $state -ne 'device') { throw 'Device not authorized or offline' }
adb devices -l
