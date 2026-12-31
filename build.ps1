# Tests, builds and signs the app. Needs the two Google packages unpacked in .\sdk (see README.md).
# The signing key is made once and kept in the folder pickacall-key in your user folder. Keep it private and backed up.
# Needs PowerShell 7 and a JDK. Only tried with version 11. Example: .\build.ps1 -Jdk 'C:\Program Files\Java\jdk-11.0.11\bin'
param([string]$Jdk = 'C:\Program Files\Java\jdk-11.0.11\bin')
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$tools = "$root\sdk\build-tools"
$androidJar = "$root\sdk\platform\android.jar"
$keyDir = "$HOME\pickacall-key"
$out = "$root\build"
function Invoke-Step($name, [scriptblock]$run) {
    Write-Host "== $name" -ForegroundColor Cyan
    & $run
    if ($LASTEXITCODE -ne 0) { throw "$name failed" }
}
if (Test-Path "$out") { Remove-Item "$out" -Recurse -Force }
New-Item -ItemType Directory -Force "$out\test", "$out\classes", "$out\dex" | Out-Null

$core = (Get-ChildItem "$root\src\au\family\approvedcalls\core\*.java").FullName
$all = (Get-ChildItem "$root\src" -Recurse -Filter *.java).FullName
Invoke-Step 'Compile tests' { & "$jdk\javac.exe" --release 8 '-Xlint:-options' -encoding UTF-8 -d "$out\test" $core "$root\test\CoreTest.java" }
Invoke-Step 'Run tests' { & "$jdk\java.exe" -cp "$out\test" CoreTest }
Invoke-Step 'Icons' { & "$tools\aapt2.exe" compile --dir "$root\res" -o "$out\res.zip" }
Invoke-Step 'Package' { & "$tools\aapt2.exe" link -o "$out\raw.apk" --manifest "$root\AndroidManifest.xml" -I $androidJar --java "$out\gen" "$out\res.zip" }
Invoke-Step 'Compile app' { & "$jdk\javac.exe" -source 8 -target 8 '-Xlint:-options' -encoding UTF-8 -bootclasspath $androidJar -classpath "$tools\core-lambda-stubs.jar" -d "$out\classes" $all "$out\gen\au\family\approvedcalls\R.java" }
$classes = (Get-ChildItem "$out\classes" -Recurse -Filter *.class).FullName
Invoke-Step 'Convert for Android' { & "$jdk\java.exe" -cp "$tools\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 33 --lib $androidJar --output "$out\dex" $classes }
Invoke-Step 'Add code' { & "$jdk\jar.exe" uf "$out\raw.apk" -C "$out\dex" classes.dex }
Invoke-Step 'Align' { & "$tools\zipalign.exe" -f 4 "$out\raw.apk" "$out\aligned.apk" }

if (-not (Test-Path "$keyDir\pickacall.p12")) {
    New-Item -ItemType Directory -Force $keyDir | Out-Null
    $bytes = [byte[]]::new(24)
    [Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
    [IO.File]::WriteAllText("$keyDir\password.txt", [Convert]::ToHexString($bytes))
    Invoke-Step 'Make signing key' { & "$jdk\keytool.exe" -genkeypair -keystore "$keyDir\pickacall.p12" -storetype PKCS12 '-storepass:file' "$keyDir\password.txt" -alias key -keyalg RSA -keysize 3072 -validity 10950 -dname 'CN=Pickacall' }
}
Invoke-Step 'Sign' { & "$jdk\java.exe" -jar "$tools\lib\apksigner.jar" sign --ks "$keyDir\pickacall.p12" --ks-pass "file:$keyDir\password.txt" --out "$root\Pickacall.apk" "$out\aligned.apk" }
Invoke-Step 'Check signature' { & "$jdk\java.exe" -jar "$tools\lib\apksigner.jar" verify "$root\Pickacall.apk" }
Invoke-Step 'Permissions in the finished app' { & "$tools\aapt2.exe" dump permissions "$root\Pickacall.apk" }
Get-FileHash "$root\Pickacall.apk" | Format-List Hash, Path
