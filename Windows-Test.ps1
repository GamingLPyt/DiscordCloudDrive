param([Parameter(Mandatory=$true)][ValidatePattern('^[D-Zd-z]$')][string]$Letter)
$ErrorActionPreference='Stop'
$root = $Letter + ':\'
if (!(Test-Path -LiteralPath $root)) {throw "Drive unavailable: $root"}
$dir = Join-Path $root ("DiscordCloudDrive-Test-" + [guid]::NewGuid().ToString('N'))
$path = Join-Path $dir 'probe.bin'
$renamed = Join-Path $dir 'test.bin'
[void][IO.Directory]::CreateDirectory($dir)
$bytes=New-Object byte[] (22MB)
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$sha256 = [Security.Cryptography.SHA256]::Create()
try {
    $rng.GetBytes($bytes)
    $hash = [BitConverter]::ToString($sha256.ComputeHash($bytes)).Replace('-','')
} finally {
    $rng.Dispose()
    $sha256.Dispose()
}
[IO.File]::WriteAllBytes($path,$bytes)
[IO.File]::Move($path,$renamed)
Write-Host "Expected SHA-256 $hash"
Write-Host "Wait for pending uploads = 0. Disconnect and reconnect the same profile and drive letter in DiscordCloudDrive."
[void](Read-Host "Press Enter after reconnecting")
if ((Get-FileHash -LiteralPath $renamed -Algorithm SHA256).Hash -ne $hash) {throw "Verification failed. Check $renamed"}
[IO.File]::Delete($renamed)
[IO.Directory]::Delete($dir)
Write-Host 'OK - write, rename, remount, read, SHA-256 and delete.'
