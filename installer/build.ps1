param(
    [string]$Maven = 'mvn.cmd',
    [string]$Nsis = 'makensis.exe'
)

$ErrorActionPreference = 'Stop'
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    & $Maven -B -ntp clean verify "-Dinstaller.nsis=$Nsis"
    if ($LASTEXITCODE) { throw 'Maven build failed' }
} finally {
    Pop-Location
}
