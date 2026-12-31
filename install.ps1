# Installs or updates Pickacall on the phone and makes it the call checker and the SMS app.
# Sets no locks, and the app blocks nothing until a parent sets a PIN and switches it on.
. "$PSScriptRoot\common.ps1"
if ("$(& $adb get-state 2>&1)" -ne 'device') { Write-Host 'Phone not ready: plugged in, unlocked, USB debugging approved?' -ForegroundColor Yellow; return }
if (-not (Test-Model)) { return }
Write-Host '== Installing' -ForegroundColor Cyan
& $adb install -r "$PSScriptRoot\Pickacall.apk"
if ($LASTEXITCODE -ne 0) { Write-Host 'Install failed. Nothing else was changed.' -ForegroundColor Red; return }
Write-Host '== Allowing it to see Contacts and check calls' -ForegroundColor Cyan
& $adb shell pm grant --user 0 $app android.permission.READ_CONTACTS
& $adb shell pm grant --user 0 $app android.permission.WRITE_CONTACTS
& $adb shell cmd role add-role-holder --user 0 android.app.role.CALL_SCREENING $app
& $adb shell cmd role add-role-holder --user 0 android.app.role.CALL_REDIRECTION $app
& $adb shell cmd role add-role-holder --user 0 android.app.role.SMS $app
Write-Host '== Result (all three lines should say au.family.approvedcalls)' -ForegroundColor Cyan
"Incoming: $(& $adb shell cmd role get-role-holders --user 0 android.app.role.CALL_SCREENING)"
"Outgoing: $(& $adb shell cmd role get-role-holders --user 0 android.app.role.CALL_REDIRECTION)"
"Texts:    $(& $adb shell cmd role get-role-holders --user 0 android.app.role.SMS)"
