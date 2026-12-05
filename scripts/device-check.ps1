param([string]$Adb = 'adb')
$ErrorActionPreference = 'Stop'
& $Adb devices -l
if ($LASTEXITCODE -ne 0) { throw 'Không chạy được ADB.' }
& $Adb shell getprop ro.product.model
& $Adb shell getprop ro.build.version.release
& $Adb shell settings get secure default_input_method
Write-Output 'Sau khi tự bật/chọn Luma trong Android và đặt Telex, chạy .\gradlew.bat :app:connectedDebugAndroidTest'
Write-Output 'Script này không đọc nội dung gõ và không thay bàn phím mặc định.'
