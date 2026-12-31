# Reads the locks on the phone. Changes nothing and does not need Rooted debugging.
# Run it after every restart. It shows no phone numbers or names.
. "$PSScriptRoot\common.ps1"
if ("$(& $adb get-state 2>&1)" -ne 'device') { Write-Host 'Phone not ready: plugged in, unlocked, USB debugging approved?' -ForegroundColor Yellow; return }
if (-not (Test-Model)) { return }

Write-Host "`nLocks (nothing is changed)" -ForegroundColor Cyan
foreach ($r in 'CALL_SCREENING', 'CALL_REDIRECTION', 'SMS') { Test-Line "Pickacall holds $r" $app (& $adb shell cmd role get-role-holders --user 0 "android.app.role.$r") }
foreach ($r in $restrictions + $familyLinkLocks) { Test-Line "Lock $r" 'true' (& $adb shell pm get-user-restriction --user 0 $r) }
foreach ($p in $blockedApps) { Test-Line "Blocked in Family Link: $p" 'True' (Test-Hidden $p) }

Write-Host "`nFor information" -ForegroundColor Cyan
"Minutes since the phone started: $([math]::Round([double]("$(& $adb shell cat /proc/uptime)" -split ' ')[0] / 60))"
"User numbers on the phone:       $((& $adb shell pm list users | Select-String -Pattern 'UserInfo\{(\d+)' | ForEach-Object { $_.Matches[0].Groups[1].Value }) -join ', ') (0 is the main user, 10 is the supervising profile)"
"User now in use:                 $(& $adb shell am get-current-user)"
"User switcher setting:           $(& $adb shell settings get global user_switcher_enabled)"
"Pickacall version:          $("$(& $adb shell dumpsys package $app | Select-String -Pattern 'versionName=' | Select-Object -First 1)".Trim())"
"Rooted debugging active now:     $("$(& $adb shell id -u)".Trim() -eq '0')"
if ($script:bad) { Write-Host "`n$($script:bad) check(s) failed." -ForegroundColor Red } else { Write-Host "`nAll locks are on." -ForegroundColor Green }
