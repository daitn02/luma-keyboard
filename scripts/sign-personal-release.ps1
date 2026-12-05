param(
    [string]$SdkRoot = 'C:/DevTools/android-sdk',
    [string]$LegacyDebugKeystore = (Join-Path $env:USERPROFILE '.android/debug.keystore'),
    [switch]$CreateMigration
)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$signingRoot = Join-Path $projectRoot '.signing'
$keyPath = Join-Path $signingRoot 'luma-personal-release.p12'
$passwordPath = Join-Path $signingRoot 'password.dpapi'
$lineagePath = Join-Path $signingRoot 'debug-to-release.lineage'
$signer = Join-Path $SdkRoot 'build-tools/36.0.0/apksigner.bat'
$keytool = Join-Path $env:JAVA_HOME 'bin/keytool.exe'
$unsigned = Join-Path $projectRoot 'app/build/outputs/apk/release/app-release-unsigned.apk'
$metadata = Get-Content -LiteralPath (Join-Path $projectRoot 'app/build/outputs/apk/release/output-metadata.json') -Raw | ConvertFrom-Json
$version = $metadata.elements[0].versionName
$outputPath = Join-Path $projectRoot "outputs/LumaKeyboard-$version-release.apk"
$migrationPath = Join-Path $projectRoot "work/LumaKeyboard-$version-migration.apk"
$requiredPaths = @($signer, $keytool, $unsigned)
if ($CreateMigration) { $requiredPaths += $LegacyDebugKeystore }
foreach ($requiredPath in $requiredPaths) {
    if (-not (Test-Path -LiteralPath $requiredPath)) { throw "Missing signing prerequisite: $requiredPath" }
}
if ((Test-Path -LiteralPath $keyPath) -ne (Test-Path -LiteralPath $passwordPath)) {
    throw 'Incomplete signing credentials. Preserve the existing key; restore its matching password.'
}
if (-not (Test-Path -LiteralPath $keyPath) -and (Test-Path -LiteralPath (Join-Path $projectRoot 'docs/release-signing-certificate.json'))) {
    throw 'A release certificate is registered. Restore .signing instead of generating a different key.'
}
New-Item -ItemType Directory -Force -Path $signingRoot | Out-Null
$currentSid = [System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value
& icacls.exe $signingRoot /inheritance:r /grant:r "*${currentSid}:(OI)(CI)F" '*S-1-5-18:(OI)(CI)F' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Cannot restrict signing directory permissions.' }
function Invoke-Signer([string[]]$SignerArguments) {
    & $signer @SignerArguments
    if ($LASTEXITCODE -ne 0) { throw 'Android signing tool failed.' }
}
try {
    if (-not (Test-Path -LiteralPath $keyPath)) {
        $randomBytes = New-Object byte[] 36
        $random = [System.Security.Cryptography.RandomNumberGenerator]::Create()
        try { $random.GetBytes($randomBytes) } finally { $random.Dispose() }
        $env:LUMA_PERSONAL_SIGNING_PASSWORD = [Convert]::ToBase64String($randomBytes)
        $securePassword = ConvertTo-SecureString $env:LUMA_PERSONAL_SIGNING_PASSWORD -AsPlainText -Force
        $securePassword | ConvertFrom-SecureString | Set-Content -LiteralPath $passwordPath -Encoding ascii
        & $keytool -genkeypair -keystore $keyPath -storetype PKCS12 -alias luma-personal-release -keyalg RSA -keysize 3072 -validity 10950 -dname 'CN=Luma Personal Release, O=Luma' -storepass:env LUMA_PERSONAL_SIGNING_PASSWORD -keypass:env LUMA_PERSONAL_SIGNING_PASSWORD -noprompt
        if ($LASTEXITCODE -ne 0) { throw 'Release key creation failed; preserve credentials for recovery.' }
    } else {
        $securePassword = (Get-Content -LiteralPath $passwordPath -Raw).Trim() | ConvertTo-SecureString
        $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePassword)
        try { $env:LUMA_PERSONAL_SIGNING_PASSWORD = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer) }
        finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    }
    $newSigner = @('--ks', $keyPath, '--ks-key-alias', 'luma-personal-release', '--ks-pass', 'env:LUMA_PERSONAL_SIGNING_PASSWORD')
    $oldSigner = @('--ks', $LegacyDebugKeystore, '--ks-key-alias', 'AndroidDebugKey', '--ks-pass', 'pass:android')
    if ($CreateMigration -and -not (Test-Path -LiteralPath $lineagePath)) {
        # Signature permission continuity is required for AndroidX's package-owned receiver permission.
        Invoke-Signer (@('rotate', '--out', $lineagePath, '--old-signer') + $oldSigner + @('--set-installed-data', 'true', '--set-rollback', 'false', '--set-shared-uid', 'false', '--set-permission', 'true', '--set-auth', 'false', '--new-signer') + $newSigner)
    }
    # The delivered APK uses only the new release certificate on every supported API.
    Invoke-Signer (@('sign') + $newSigner + @('--v4-signing-enabled', 'false', '--out', $outputPath, $unsigned))
    # One-time migration retains data on the existing API28+ debug installation.
    if ($CreateMigration) {
        Invoke-Signer (@('sign') + $oldSigner + @('--next-signer') + $newSigner + @('--lineage', $lineagePath, '--rotation-min-sdk-version', '28', '--v4-signing-enabled', 'false', '--out', $migrationPath, $unsigned))
        Invoke-Signer @('verify', '--min-sdk-version', '28', $migrationPath)
    }
    Invoke-Signer @('verify', '--verbose', '--print-certs', $outputPath)
    Write-Output "Signed release: $outputPath"
    Write-Output 'Private key and Windows-protected password remain in .signing; never include them in source archives.'
} finally {
    $env:LUMA_PERSONAL_SIGNING_PASSWORD = $null
    if ($securePassword) { $securePassword.Dispose() }
}
