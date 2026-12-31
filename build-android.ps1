# Windows build. Keeps environment changes scoped to this invocation.
[CmdletBinding()]
param([switch]$Offline)

$ErrorActionPreference = 'Stop'
$oldPath = $env:Path
$oldJava = $env:JAVA_HOME
$oldLib = $env:LIB
$oldAndroid = $env:ANDROID_HOME
$oldCargo = $env:CARGO_NET_OFFLINE
Push-Location -LiteralPath $PSScriptRoot
try {
    $studioJdk = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
    if (Test-Path -LiteralPath "$studioJdk\bin\java.exe") { $env:JAVA_HOME = $studioJdk }
    if (!$env:ANDROID_HOME) { $env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
    $env:Path = "$env:JAVA_HOME\bin;$env:USERPROFILE\.cargo\bin;$env:Path"

    # Use the local host SDK if this workstation has MSVC but no full Windows SDK.
    $localSdk = Join-Path $PSScriptRoot 'build\host-sdk'
    if ((Test-Path -LiteralPath "$localSdk\kernel32.lib") -and (Test-Path -LiteralPath "$localSdk\ucrt.lib")) {
        $tools = Get-ChildItem -Path "$env:ProgramFiles\Microsoft Visual Studio\2022\*\VC\Tools\MSVC\*" -Directory -ErrorAction SilentlyContinue |
            Where-Object { Test-Path -LiteralPath "$($_.FullName)\bin\Hostx64\x64\link.exe" } |
            Sort-Object Name -Descending | Select-Object -First 1
        if ($tools) {
            $env:Path = "$($tools.FullName)\bin\Hostx64\x64;$env:Path"
            $env:LIB = "$($tools.FullName)\lib\x64;$localSdk;$env:LIB"
        }
    }

    $gradleArgs = @(':app:testDebugUnitTest', ':app:lintRelease', ':app:assembleRelease', '--console=plain')
    if ($Offline) {
        $gradleArgs += '--offline'
        $env:CARGO_NET_OFFLINE = 'true'
    }
    & cargo test --manifest-path core/Cargo.toml --locked
    if ($LASTEXITCODE -ne 0) { throw 'Rust tests failed.' }
    & .\android\gradlew.bat -p android @gradleArgs
    if ($LASTEXITCODE -ne 0) { throw 'Gradle checks or APK build failed.' }
    $apk = Get-Item -LiteralPath 'android\app\build\outputs\apk\release\app-release.apk'
    Write-Output "Built $($apk.FullName) ($($apk.Length) bytes)"
}
finally {
    Pop-Location
    $env:Path = $oldPath
    $env:JAVA_HOME = $oldJava
    $env:LIB = $oldLib
    $env:ANDROID_HOME = $oldAndroid
    $env:CARGO_NET_OFFLINE = $oldCargo
}
