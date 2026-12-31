# Opens a screen of the app on the phone and lists the size of each part, to find squashed or cut-off parts.
# Shows no names, numbers or messages. Changes nothing. Example: .\layout.ps1 TextsActivity
param([ValidateSet('TextsActivity', 'MainActivity')][string]$Screen = 'TextsActivity')
. "$PSScriptRoot\common.ps1"
if ("$(& $adb get-state 2>&1)" -ne 'device') { Write-Host 'Phone not ready: plugged in, unlocked, USB debugging approved?' -ForegroundColor Yellow; return }
if (-not (Test-Model)) { return }
& $adb shell am start -W -n "$app/.$Screen" | Select-String -Pattern 'Status'
Start-Sleep 2
$front = "$(& $adb shell "dumpsys window | grep mCurrentFocus")"
if ($front -notmatch "\.$Screen\}") { Write-Host "$Screen is not in front, so it was not measured. Unlock the phone and do not touch it. In front: $(($front -split ' ')[-1])" -ForegroundColor Yellow; return }
$dump = '/data/local/tmp/layout.xml'
$xml = "$(& $adb shell "uiautomator dump $dump >/dev/null 2>&1; cat $dump; rm -f $dump")"
$density = [double]("$(& $adb shell wm density)" -replace '\D+(\d+).*', '$1') / 160
$parts = [regex]::Matches($xml, '<node [^>]*?class="([^"]+)" package="au\.family\.approvedcalls"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
if (-not $parts.Count) { Write-Host 'Nothing read. Is the phone unlocked?' -ForegroundColor Yellow; return }
Write-Host "`n$Screen, sizes in dp (a button should be about 48 or more)" -ForegroundColor Cyan
foreach ($m in $parts) {
    $l, $t, $r, $b = 2..5 | ForEach-Object { [int]$m.Groups[$_].Value }
    $w = [math]::Round(($r - $l) / $density); $h = [math]::Round(($b - $t) / $density)
    $squashed = $w -lt 8 -or $h -lt 8
    Write-Host ('{0,-14} width {1,4}  height {2,4}  top {3,4}{4}' -f ($m.Groups[1].Value -split '\.')[-1], $w, $h, [math]::Round($t / $density), $(if ($squashed) { '   SQUASHED' })) -ForegroundColor $(if ($squashed) { 'Red' } else { 'Gray' })
}
