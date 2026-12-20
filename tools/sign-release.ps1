<#
Signs the release bundle for Google Play. The first run also creates your upload key.
You choose the password here; it is never written to a file.
#>
param(
    [string]$KeyStore = (Join-Path $env:USERPROFILE 'CarLeveller-upload.jks'),
    # Passed on to keytool and jarsigner, which otherwise ask for the password.
    [string[]]$PasswordArgs = @()
)
$ErrorActionPreference = 'Stop'
$build = Join-Path (Split-Path $PSScriptRoot) 'app\build'
$bundle = Join-Path $build 'outputs\bundle\release\app-release.aab'
$signed = Join-Path $build 'CarLeveller-release.aab'
if (-not (Test-Path $bundle)) { throw "No release bundle yet. Run: gradlew.bat bundleRelease" }

$jdk = @($env:JAVA_HOME; (Get-ChildItem 'C:\Android\jdk' -Directory -ErrorAction SilentlyContinue).FullName) |
    Where-Object { $_ -and (Test-Path "$_\bin\jarsigner.exe") } | Select-Object -First 1
if (-not $jdk) { throw 'JDK not found. Set JAVA_HOME to a JDK 17 folder.' }

if (-not (Test-Path $KeyStore)) {
    Write-Host "Creating your upload key: $KeyStore"
    Write-Host 'Choose a password of at least 6 characters and keep it in your password manager.'
    & "$jdk\bin\keytool.exe" -genkeypair -keystore $KeyStore -storetype PKCS12 -alias upload -keyalg RSA -keysize 4096 -validity 10950 -dname 'CN=CarLeveller' @PasswordArgs
    if ($LASTEXITCODE) { throw 'The key was not created.' }
}
Write-Host 'Signing. Enter the key password when asked.'
& "$jdk\bin\jarsigner.exe" -keystore $KeyStore -digestalg SHA-256 -sigalg SHA256withRSA -signedjar $signed @PasswordArgs $bundle upload | Select-Object -Last 3
if ($LASTEXITCODE) { throw 'Signing failed. Check the password.' }
$check = & "$jdk\bin\jarsigner.exe" -verify $signed
if ($LASTEXITCODE -or -not ($check -match 'jar verified')) { throw 'The signed file did not verify.' }
Write-Host "Ready to upload: $signed"
Write-Host "Back up $KeyStore and keep it private."
