# Builds what a release carries, with the names the apps look for: the signed phone APK and the Windows installer.
# Nothing is published.   Release.cmd            both
#                         Release.cmd -ApkOnly   the phone app alone
param(
    [string]$Key = 'X:\My Drive\CrescendoTime\GitHub signing keys\cindercream-time.zip',
    [switch]$ApkOnly
)
$ErrorActionPreference = 'Stop'
$repo = Split-Path $PSScriptRoot
Set-Location $repo

function Invoke-Step([string]$what, [scriptblock]$command) {
    Write-Host "== $what"
    & $command
    if ($LASTEXITCODE) { throw "$what failed" }
}

$version = [regex]::Match((Get-Content app\build.gradle.kts -Raw), 'versionName = "([\d.]+)"').Groups[1].Value
# the Windows app and its installer carry the number too, and the apps compare it with the release's
foreach ($pair in @(@('windows\build.gradle.kts', "packageVersion = `"$version`""), @('windows\installer\setup.iss', "AppVersion=$version"),
        @('windows\installer\setup.iss', "OutputBaseFilename=CinderCreamTime-Setup-$version"))) {
    if (-not (Get-Content $pair[0] -Raw).Contains($pair[1])) { throw "$($pair[0]) does not say $($pair[1])" }
}
if (-not (Test-Path $Key)) { throw "The signing key is not at $Key" }
$out = New-Item -ItemType Directory -Force "dist\$version"

# the key stays in the folder only while Gradle signs
$copies = 'signing.properties', 'cindercream.jks'
try {
    Expand-Archive $Key $repo -Force
    Invoke-Step 'Phone APK' { .\gradlew.bat :app:assembleRelease :app:testDebugUnitTest -PphoneOnly --console=plain }
} finally {
    Remove-Item $copies -ErrorAction SilentlyContinue
}
Copy-Item app\build\outputs\apk\release\app-release.apk "$out\CinderCreamTime-$version.apk" -Force

if (-not $ApkOnly) {
    $iscc = "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe"
    $jdk = (Get-ChildItem 'C:\Program Files\Eclipse Adoptium' -Filter 'jdk-17*' | Select-Object -Last 1).FullName
    $before = $env:JAVA_HOME
    try {
        $env:JAVA_HOME = $jdk
        Invoke-Step 'Windows app' { .\gradlew.bat -p windows createDistributable --console=plain }
    } finally {
        $env:JAVA_HOME = $before
    }
    # the composer's Python packages and source sit beside the repository; see README
    Invoke-Step 'Gather the installer files' { & ..\music-gen\venv-rocm\Scripts\python.exe -B windows\installer\stage.py ..\music-gen\venv-rocm ..\music-gen\src 'C:\Program Files\FFmpeg\bin' }
    Invoke-Step 'Installer' { & $iscc /Q windows\installer\setup.iss }
    Copy-Item "windows\build\installer\CinderCreamTime-Setup-$version.exe" $out -Force
}
Get-ChildItem $out | Select-Object Name, Length
