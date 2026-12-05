# Ký và cập nhật Luma release cá nhân

Được người dùng yêu cầu ngày2026-12-05. Phiên bản0.4.1/code9, applicationId giữ nguyên dev.luma.keyboard. Không publish cửa hàng.

Khóa PKCS12/RSA3072 và password DPAPI nằm trong .signing, chỉ SID người dùng Windows hiện tại và SYSTEM có quyền. Chứng thư công khai ghi trong release-signing-certificate.json. Không đưa .signing hoặc mật khẩu vào source zip/Git/APK. Giữ bản sao khóa và xuất password an toàn từ tài khoản Windows hiện tại trước khi chuyển PC; DPAPI không tự giải mã được bằng tài khoản/máy khác. Script từ chối tạo khóa thay thế nếu dự án đã đăng ký chứng thư.

- Build và kiểm tra: gradlew.bat :app:assembleRelease :app:testReleaseUnitTest :app:lintRelease
- Ký: scripts/sign-personal-release.ps1. Mặc định chỉ tạo APK release bằng khóa mới, không phụ thuộc debug key.
- Chỉ lần chuyển debug→release đầu tiên: thêm -CreateMigration. Script dùng debug certificate cũ để chứng minh rotation trên API28+, giữ installed-data và signature-permission continuity (quyền receiver AndroidX yêu cầu), không bật rollback/sharedUid/auth. Cài migration APK trong work rồi APK release chính trong outputs. OPPO đã hoàn tất cả hai, firstInstallTime không đổi và APK đang cài khớp SHA256 với gói giao.
- Các lần sau: tăng versionCode, ký bằng cùng khóa release và adb install -r APK release. Không dùng debug key cũ hoặc tự gỡ app. Không chạy lại migration cho máy đã chuyển xong.
- Đóng gói: python scripts/package-personal-release.py --serial <serial>. Tool kiểm tra signature,16KiBzipalign, debuggable/DEX,99testReleaseUnitTest/lintRelease, native reports và SHA APK trên máy trước đóng gói; không đưa khóa vào zip.

Release giữ JNI/engine không minify để tránh thay đổi cơ chế nhận dạng; không đánh đồng build release với chứng nhận chất lượng toàn bộ thiết bị/tính năng. Kết quả trong docs/qa/release-0.4.1-contract.json và báo cáo outputs.

Nguồn: https://developer.android.com/tools/apksigner ; https://developer.android.com/studio/publish/app-signing
