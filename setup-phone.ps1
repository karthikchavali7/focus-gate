# Focus Gate: one-shot phone setup over USB.
# Installs the app and switches on every permission it needs, so you don't have to
# click through Usage access, Accessibility, "Restricted settings", uninstall protection and battery.
#
# Before running, on the phone:
#   Settings > About phone > tap "Build number" 7 times (enables Developer options)
#   Settings > Developer options > USB debugging: ON
#   Connect the phone by USB and tap "Allow" on the "Allow USB debugging?" prompt.
#
# Run from PowerShell:   powershell -ExecutionPolicy Bypass -File .\setup-phone.ps1

$ErrorActionPreference = 'Stop'
$root  = $PSScriptRoot
$tools = Join-Path $root 'platform-tools'
$adb   = Join-Path $tools 'adb.exe'
$apk   = Join-Path $root 'apk\FocusGate.apk'
$pkg   = 'dev.focusgate'
$svc   = "$pkg/$pkg.BlockerService"

function Step($msg) { Write-Host "`n==> $msg" -ForegroundColor Cyan }

# 1. Get Google's adb tool (about 10 MB, kept next to this script on D:).
if (-not (Test-Path $adb)) {
    Step 'Downloading Android platform-tools (adb) from Google'
    $zip = Join-Path $root 'platform-tools.zip'
    Invoke-WebRequest 'https://dl.google.com/android/repository/platform-tools-latest-windows.zip' -OutFile $zip
    Expand-Archive $zip -DestinationPath $root -Force
    Remove-Item $zip
}

# 2. Make sure exactly one phone is connected and authorised.
Step 'Looking for your phone'
& $adb start-server | Out-Null
$devices = (& $adb devices) -split "`n" | Where-Object { $_ -match "`tdevice$" }
if ($devices.Count -ne 1) {
    Write-Host 'No authorised phone found (or more than one). Check USB debugging and tap "Allow" on the phone.' -ForegroundColor Red
    & $adb devices
    exit 1
}

# 3. Install (or update) the app.
Step 'Installing Focus Gate'
& $adb install -r $apk

# 4. Grant everything Android normally makes you click through.
Step 'Allowing restricted settings and usage access'
& $adb shell appops set $pkg ACCESS_RESTRICTED_SETTINGS allow 2>$null   # Android 13+; harmless on older phones
& $adb shell appops set $pkg GET_USAGE_STATS allow

Step 'Turning on the blocker (accessibility service)'
$current = (& $adb shell settings get secure enabled_accessibility_services).Trim()
if ($current -eq 'null' -or [string]::IsNullOrWhiteSpace($current)) { $new = $svc }
elseif ($current -split ':' -contains $svc) { $new = $current }
else { $new = "$current`:$svc" }           # keep any accessibility apps you already use
& $adb shell settings put secure enabled_accessibility_services $new
& $adb shell settings put secure accessibility_enabled 1

Step 'Turning on uninstall protection'
& $adb shell dpm set-active-admin "$pkg/.AdminReceiver" 2>$null

Step 'Letting it run in the background (battery)'
& $adb shell cmd deviceidle whitelist "+$pkg" | Out-Null
& $adb shell cmd appops set $pkg RUN_ANY_IN_BACKGROUND allow 2>$null

# 5. Open the app so you can see the green status line.
& $adb shell monkey -p $pkg -c android.intent.category.LAUNCHER 1 | Out-Null
Write-Host "`nDone. Focus Gate is open on your phone. Every setup step should show a check mark." -ForegroundColor Green
Write-Host 'You can now turn USB debugging off again (Settings > Developer options).'
