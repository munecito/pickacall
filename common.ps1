# Shared by the other scripts.
$adb = 'C:\platform-tools\adb.exe'
$app = 'au.family.approvedcalls'
# The only model this was tested on (Galaxy S10e). The scripts stop on any other. Read "Other phones" in README.md before changing it.
$model = 'SM-G970F'
# Set from the laptop.
$restrictions = 'disallow_config_default_apps', 'no_control_apps'
# Set by Family Link, only checked here. no_add_user: Family Link > Device settings > Add/Remove user must stay OFF.
$familyLinkLocks = 'no_safe_boot', 'no_add_user'
# Must stay blocked in Family Link: the two other SMS apps, and the app that adds contacts.
# Android 17 refuses to stop single permissions from the laptop (appops), so Family Link has to do this.
$blockedApps = 'com.google.android.apps.messaging', 'com.android.messaging', 'com.google.android.contacts'

# True when the connected phone is the model above.
function Test-Model {
    $found = "$(& $adb shell getprop ro.product.model)".Trim()
    if ($found -eq $model) { return $true }
    Write-Host "This phone is '$found', but the scripts are set for '$model' in common.ps1. Stopped." -ForegroundColor Red
    return $false
}

function Test-Installed($p) { [bool]"$(& $adb shell pm path --user 0 $p 2>$null)" }

# True when Family Link has blocked the app: Android then hides it.
function Test-Hidden($p) { "$(& $adb shell "dumpsys package $p" 2>$null | Select-String -Pattern '^\s*User 0:' | Select-Object -First 3)" -match 'hidden=true' }

$script:bad = 0
function Test-Line($name, $want, $got) {
    $g = "$(@($got)[0])".Trim()
    if ($g -eq $want) { Write-Host "OK      $name" -ForegroundColor Green }
    else { Write-Host "FAILED  $name (wanted $want, got $g)" -ForegroundColor Red; $script:bad++ }
}

# True when the right phone is connected and rooted debugging is active.
function Connect-Phone {
    if ("$(& $adb get-state 2>&1)" -ne 'device') { Write-Host 'Phone not ready: plugged in, unlocked, USB debugging approved?' -ForegroundColor Yellow; return $false }
    if (-not (Test-Model)) { return $false }
    if (-not (Test-Installed $app)) { Write-Host 'Pickacall is not installed. Stopped.' -ForegroundColor Red; return $false }
    & $adb root | Out-Host
    Start-Sleep 3
    & $adb wait-for-device
    if ("$(& $adb shell id -u)".Trim() -ne '0') { Write-Host 'Rooted debugging is not on. Nothing was changed.' -ForegroundColor Red; return $false }
    return $true
}

function Invoke-Helper($mode) {
    $apk = ("$(@(& $adb shell pm path --user 0 $app)[0])" -replace '^package:', '').Trim()
    & $adb shell "CLASSPATH=$apk app_process /system/bin $app.LockHelper $mode" 2>&1 | Select-Object -Last 1
}
