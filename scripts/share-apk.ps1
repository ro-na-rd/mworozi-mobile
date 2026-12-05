# Builds the Android app, serves the APK on the local network, and opens a QR code. Scan the code with the phone's
# camera to download and install the app. The app uses the live backend (https://mworozi.rw/api/v1/), the same one as
# the web app; the phone only needs this PC for the download, on the same Wi-Fi.
#   .\scripts\share-apk.ps1
# Or give the address yourself:   .\scripts\share-apk.ps1 -Ip 192.168.0.105
# For a backend running on this PC (port 4001) instead:   .\scripts\share-apk.ps1 -LocalApi

param(
    [string]$Ip = "",
    # 8080 is often held by Docker/WSL after a reboot.
    [int]$Port = 8090,
    [int]$ApiPort = 4001,
    [switch]$LocalApi
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$share = Join-Path $root 'build\share'

if (-not $Ip) {
    $Ip = (Get-NetIPAddress -AddressFamily IPv4 |
        Where-Object { $_.InterfaceAlias -match 'Wi-Fi|Wireless|WLAN' -and $_.IPAddress -notlike '169.254.*' } |
        Select-Object -First 1).IPAddress
}
if (-not $Ip) { throw 'No Wi-Fi address found. Run again with -Ip <your PC address>.' }
Write-Host "PC address on Wi-Fi: $Ip"

# 1. Build the debug app, pointing it at the live API (or this PC's, with -LocalApi).
$api = if ($LocalApi) { "http://${Ip}:${ApiPort}/api/v1/" } else { 'https://mworozi.rw/api/v1/' }
Write-Host "The app will use: $api"
Push-Location $root
try {
    & .\gradlew.bat :app:assembleDebug --offline "-PapiBaseUrl=$api"
    if ($LASTEXITCODE -ne 0) { throw 'The build failed. See the messages above.' }
} finally {
    Pop-Location
}

# 2. Copy the APK to the folder that will be served.
New-Item -ItemType Directory -Force -Path $share | Out-Null
$apk = Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk'
Copy-Item $apk (Join-Path $share 'mworozi.apk') -Force

# The page the QR code opens: the app's icon and name, a download button and how to install it.
Copy-Item (Join-Path $root 'app\src\main\res\mipmap-xxxhdpi\ic_launcher.png') (Join-Path $share 'icon.png') -Force
$page = Get-Content -Raw -Encoding UTF8 (Join-Path $PSScriptRoot 'install-page.html')
$page = $page.Replace('{{BUILT}}', (Get-Date -Format 'd MMM yyyy, HH:mm'))
[System.IO.File]::WriteAllText((Join-Path $share 'index.html'), $page, (New-Object System.Text.UTF8Encoding $false))

# 3. QR code (installs the qrcode package on first use).
$url = "http://${Ip}:${Port}/"
$qr = Join-Path $share 'qr.png'
$py = @"
import sys
try:
    import qrcode
except ImportError:
    import subprocess
    subprocess.check_call([sys.executable, '-m', 'pip', 'install', '-q', 'qrcode[pil]'])
    import qrcode
qrcode.make(sys.argv[1]).save(sys.argv[2])
"@
$pyFile = Join-Path $share 'make_qr.py'
Set-Content -Path $pyFile -Value $py -Encoding ascii
# pip prints warnings to stderr; read the exit code instead of letting them stop the script.
$ErrorActionPreference = 'Continue'
python $pyFile $url $qr 2>$null
$pyExit = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($pyExit -ne 0 -or -not (Test-Path $qr)) { throw 'Could not make the QR code. Check that Python is installed.' }

# 4. Serve the folder on the local network.
$listening = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
if (-not $listening) {
    Start-Process -FilePath python -ArgumentList '-m', 'http.server', $Port, '--bind', '0.0.0.0', '--directory', $share -WindowStyle Minimized
    Start-Sleep -Seconds 2
}

Write-Host ''
Write-Host "Install page:  $url  (download button and install steps)"
Write-Host "QR code:       $qr  (opened now)"
Write-Host ''
Write-Host 'On the phone: scan the QR code; the page that opens explains how to download and install the app.'
Write-Host 'If the phone cannot connect, allow Python through the Windows firewall when it asks.'
Start-Process $qr
