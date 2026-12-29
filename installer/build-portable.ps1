param([string]$Maven = 'mvn')

$ErrorActionPreference = 'Stop'
$targets = [ordered]@{
    'linux' = 'linux-x64'
    'linux-aarch64' = 'linux-arm64'
    'mac' = 'macos-x64'
    'mac-aarch64' = 'macos-arm64'
}
Push-Location (Split-Path -Parent $PSScriptRoot)
try {
    New-Item -ItemType Directory -Force -Path dist | Out-Null
    $sums = foreach ($platform in $targets.Keys) {
        $name = "DiscordCloudDrive-$($targets[$platform]).jar"
        Write-Host "Building $name"
        & $Maven -B -ntp clean package -DskipTests '-Dinstaller.skip=true' "-Djavafx.platform=$platform" | Out-Host
        if ($LASTEXITCODE) { throw "Build failed for $platform" }
        Copy-Item -LiteralPath 'target/DiscordCloudDrive.jar' -Destination "dist/$name"
        $hash = (Get-FileHash -LiteralPath "dist/$name" -Algorithm SHA256).Hash
        "$hash  $name"
    }
    $sums | Set-Content -Encoding ascii 'dist/SHA256SUMS.txt'
} finally {
    Pop-Location
}
