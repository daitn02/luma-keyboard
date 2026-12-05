param([string]$Adb = 'adb', [Parameter(Mandatory=$true)][string]$Serial)
$ErrorActionPreference = 'Stop'
$projectDir = Split-Path -Parent $PSScriptRoot
$testApk = Join-Path $projectDir 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
if (-not (Test-Path -LiteralPath $testApk)) { throw 'Build :app:assembleDebugAndroidTest trước.' }
$targetPath = & $Adb -s $Serial shell pm path dev.luma.keyboard
if (-not ($targetPath -match 'package:')) { throw 'Cài Luma trên điện thoại trước; script không tự gỡ/cài lại ứng dụng.' }
& $Adb -s $Serial install -r -t $testApk
if ($LASTEXITCODE -ne 0) { throw 'Điện thoại chưa cho phép cài gói test. Giữ nguyên ứng dụng Luma.' }
$result = & $Adb -s $Serial shell am instrument -w dev.luma.keyboard.test/androidx.test.runner.AndroidJUnitRunner
$result | Write-Output
if ($LASTEXITCODE -ne 0 -or ($result -match 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed')) { throw 'Kiểm thử thiết bị thất bại; xem output.' }
# Intentionally do not uninstall either package. UTP connectedDebugAndroidTest cleans up the target app on install failure.
