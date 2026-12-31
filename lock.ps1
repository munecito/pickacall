# Locks Pickacall on the phone so that it cannot be switched off in Settings.
# Before: app installed, PIN set, list filled, switch ON; Messages, Messaging and Contacts blocked and Add/Remove user OFF in Family Link. Developer options > Rooted debugging ON.
# Undo everything with unlock.ps1. Does not wipe anything. People can still be added in Pickacall.
. "$PSScriptRoot\common.ps1"
if (-not (Connect-Phone)) { return }
$roles = [ordered]@{ 'Checks incoming calls' = 'CALL_SCREENING'; 'Checks outgoing calls' = 'CALL_REDIRECTION'; 'Is the SMS app' = 'SMS' }

foreach ($r in $roles.Values) { & $adb shell cmd role add-role-holder --user 0 "android.app.role.$r" $app }
foreach ($p in 'READ_CONTACTS', 'WRITE_CONTACTS') { & $adb shell pm grant --user 0 $app "android.permission.$p" }
& $adb shell cmd appops set --user 0 $app AUTO_REVOKE_PERMISSIONS_IF_UNUSED ignore
$helper = Invoke-Helper 1
foreach ($r in $restrictions) { & $adb shell pm set-user-restriction --user 0 $r 1 }

Write-Host "`nResult" -ForegroundColor Cyan
foreach ($n in $roles.Keys) { Test-Line $n $app (& $adb shell cmd role get-role-holders --user 0 "android.app.role.$($roles[$n])") }
Test-Line 'Permissions and uninstall locked' 'RESULT permissions=7/7 uninstall=locked' $helper
foreach ($r in $restrictions + $familyLinkLocks) { Test-Line "Lock $r" 'true' (& $adb shell pm get-user-restriction --user 0 $r) }
foreach ($p in $blockedApps) { Test-Line "Blocked in Family Link: $p" 'True' (Test-Hidden $p) }
& $adb unroot
if ($script:bad) { Write-Host "`n$($script:bad) check(s) failed. Do not rely on the lock yet." -ForegroundColor Red }
else { Write-Host "`nAll locks are set. Now turn OFF Rooted debugging and test on the phone." -ForegroundColor Green }
