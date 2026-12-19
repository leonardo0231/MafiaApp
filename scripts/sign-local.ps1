#requires -Version 7
[CmdletBinding()]
param([Parameter(Mandatory)][ValidatePattern('^v[0-9]+\.[0-9]+\.[0-9]+$')][string]$Tag,
      [Parameter(Mandatory)][string]$Bundletool)
$ErrorActionPreference = 'Stop'
if (!$IsWindows) { throw 'Requires Windows DPAPI' }
Set-Location (Split-Path $PSScriptRoot)
$commit = git rev-parse --verify HEAD
if (!$commit -or (git rev-parse --verify "refs/tags/$Tag^{commit}") -ne $commit -or
    (git status --porcelain)) { throw 'Check out the clean, verified release tag first' }
$bash = Join-Path (Split-Path (Split-Path (Get-Command git.exe).Source)) 'bin\bash.exe'
$store = Join-Path $env:LOCALAPPDATA 'Saat-e-Sefr\Signing\ir.saate.sefr'
$expected = 'cec26a678756bbcba496804d6be4c54c0860f8c5d1b81b173a198a2491ba5ef5'
$out = "build/delivery/$Tag"
New-Item -ItemType Directory -Force $out | Out-Null
$env:TAG = $Tag
$env:GITHUB_ENV = "$out/version.env"
[IO.File]::WriteAllText((Join-Path $PWD $env:GITHUB_ENV), '')
& $bash scripts/version.sh
if ($LASTEXITCODE) { throw 'Invalid version tag' }
$version = Get-Content $env:GITHUB_ENV -Raw | ConvertFrom-StringData
$env:VERSION_CODE = $version.VERSION_CODE
$env:VERSION_NAME = $version.VERSION_NAME
if (!$env:VERSION_CODE -or "v$env:VERSION_NAME" -cne $Tag) { throw 'Version mismatch' }
$tools = Join-Path $env:ANDROID_HOME 'build-tools\36.0.0'
if ((Get-FileHash $Bundletool).Hash -ne 'a099cfa1543f55593bc2ed16a70a7c67fe54b1747bb7301f37fdfd6d91028e29') {
    throw 'Expected bundletool 1.18.3'
}
try {
    $env:ANDROID_KEYSTORE_PATH = Join-Path $store 'release.p12'
    $env:ANDROID_KEY_ALIAS = 'sefr-release'
    $secure = Get-Content (Join-Path $store 'password.dpapi') -Raw | ConvertTo-SecureString
    $env:ANDROID_KEYSTORE_PASSWORD = [Net.NetworkCredential]::new('', $secure).Password
    $env:ANDROID_KEY_PASSWORD = $env:ANDROID_KEYSTORE_PASSWORD
    $env:SIGN_TARGET = 'release'
    & .\gradlew.bat --offline --no-daemon --no-build-cache --no-configuration-cache :app:assembleRelease :app:bundleRelease
    if ($LASTEXITCODE) { throw 'Signing failed' }
} finally {
    foreach ($item in @('ANDROID_KEYSTORE_PATH','ANDROID_KEY_ALIAS','ANDROID_KEYSTORE_PASSWORD','ANDROID_KEY_PASSWORD','SIGN_TARGET')) {
        Remove-Item "Env:$item" -ErrorAction SilentlyContinue
    }
    if ($secure) { $secure.Dispose() }
}
$apk = 'app/build/outputs/apk/release/app-release.apk'
$aab = 'app/build/outputs/bundle/release/app-release.aab'
$report = & "$tools\apksigner.bat" verify --verbose --print-certs $apk
if ($LASTEXITCODE -or $report -notcontains "Signer #1 certificate SHA-256 digest: $expected" -or
    $report -notcontains 'Number of signers: 1') { throw 'APK signer mismatch' }
$manifest = & "$tools\aapt.exe" dump badging $apk
if ($LASTEXITCODE -or !$manifest[0].StartsWith("package: name='ir.saate.sefr' versionCode='$env:VERSION_CODE' versionName='$env:VERSION_NAME'") -or
    ($manifest -match '^application-debuggable')) { throw 'Unexpected APK' }
$jar = jarsigner '-J-Duser.language=en' -verify -verbose -certs $aab
if ($LASTEXITCODE -or !($jar -match 'jar verified\.') -or ($jar -match 'unsigned entries')) { throw 'Invalid bundle signature' }
$issuer = keytool '-J-Duser.language=en' -printcert -jarfile $aab
if ($LASTEXITCODE -or !(($issuer -join '').Replace(':','').ToLower().Contains($expected))) { throw 'Bundle signer mismatch' }
java -jar $Bundletool validate --bundle=$aab
if ($LASTEXITCODE) { throw 'Invalid bundle' }
$attrs = @{'package'='ir.saate.sefr'; 'android:versionName'=$env:VERSION_NAME; 'android:versionCode'=$env:VERSION_CODE}
foreach ($attr in $attrs.Keys) {
    $value = java -jar $Bundletool dump manifest --bundle=$aab "--xpath=/manifest/@$attr"
    if ($LASTEXITCODE -or $value -cne $attrs[$attr]) { throw "Invalid bundle $attr" }
}
Copy-Item $apk "$out/sefr.apk"
Copy-Item $aab "$out/sefr.aab"
[IO.File]::WriteAllText((Join-Path $PWD "$out/commit.txt"), $commit + [char]10)
$sums = foreach ($name in @('sefr.apk','sefr.aab','commit.txt')) {
    (Get-FileHash "$out/$name").Hash.ToLower() + '  ' + $name
}
[IO.File]::WriteAllText((Join-Path $PWD "$out/SHA256SUMS"), ($sums -join [char]10) + [char]10, [Text.Encoding]::ASCII)
$sums
Write-Output "Verified APK and AAB in $out"
