# Removes the locks set by lock.ps1, for example before removing the app.
# Before: Developer options > Rooted debugging ON. The app, its list and its PIN stay as they are.
. "$PSScriptRoot\common.ps1"
if (-not (Connect-Phone)) { return }
foreach ($r in $restrictions) { & $adb shell pm set-user-restriction --user 0 $r 0 }
$helper = Invoke-Helper 0

Write-Host "`nResult" -ForegroundColor Cyan
foreach ($r in $restrictions) { Test-Line "Lock $r removed" 'false' (& $adb shell pm get-user-restriction --user 0 $r) }
Test-Line 'Permissions and uninstall unlocked' 'RESULT permissions=0/7 uninstall=open' $helper
& $adb unroot
if ($script:bad) { Write-Host "`n$($script:bad) check(s) failed. Some locks may still be on." -ForegroundColor Red }
else { Write-Host "`nAll locks are removed. Family Link blocks are not changed." -ForegroundColor Green }
Write-Host 'Turn OFF Rooted debugging when finished.' -ForegroundColor Yellow
