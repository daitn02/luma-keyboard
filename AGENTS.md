# Luma Keyboard

Ứng dụng bàn phím Android cá nhân, triển khai độc lập trải nghiệm iPhone.

## Bắt đầu phiên
- Đọc `docs/STATUS.md`, sau đó mục liên quan trong `docs/ROADMAP.md`.
- Yêu cầu nguồn: `docs/requirements/`; brief hiện hành: `docs/handoff/brief-multilingual.md` và brief-bootstrap cho nền tảng.
- Mỗi lần làm một mục; `[~]` đang làm, `[x]` chỉ sau build và kiểm thử tương ứng.
- Codex điều phối và quản lý ROADMAP/STATUS/DECISIONS/AGENTS; không dùng agent khác nếu chưa được yêu cầu.
- Không ghi nhật ký nội dung gõ, không học từ mật khẩu. Theo yêu cầu mới, được học tần suất từ/cặp từ cục bộ sau khi người dùng bật riêng, có tắt/xóa/epoch chặn ghi cũ; không lưu câu thô hoặc upload model. Từ điển tay độc lập và clipboard sau khi họ bật; bỏ qua sensitive/password/incognito, TTL mục thường1giờ. Voice Việt dùng VietASR/Sherpa-ONNX, ngôn ngữ khác Vosk ngoại tuyến, micro chỉ sau thao tác người dùng, không lưu audio. Internet chỉ phục vụ tải mô hình Vosk theo yêu cầu riêng và ML Kit tải/cập nhật mô hình viết tay và dịch được user yêu cầu (tải gói explicit, dịch trên máy, không lưu lịch sử/câu dịch); công bố SDK Google có gửi số liệu sử dụng/hiệu năng. Không gửi văn bản/nét viết/audio lên dịch vụ nhận dạng.
- Kotlin; Custom View cho IME; Compose cho cài đặt; DataStore; không Material UI.
- Không dùng tài sản Apple; font hệ thống Android và icon vector tự triển khai.

## Build và test
- JDK 17; SDK Android 35; Gradle 8.11.1; AGP 8.7.3; Kotlin 2.1.21.
- `./gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`
- Kiểm thử thiết bị: `./gradlew.bat :app:connectedDebugAndroidTest` (cần emulator/điện thoại).
- Trên điện thoại cá nhân ưu tiên `scripts/run-device-tests.ps1 -Adb <adb> -Serial <serial>` sau khi bật/chọn Luma. UTP có thể tự gỡ target app khi cài test APK bị HyperOS từ chối; không dùng lại UTP trên điện thoại cá nhân.
- Không tick kiểm thử máy thật khi chỉ kiểm thử JVM/emulator.
- Không tự commit/push/publish; APK debug để cài thử, chưa dùng phát hành.
- Trước kết thúc lượt có code, cập nhật STATUS và ROADMAP, ghi rõ giới hạn kiểm chứng.
- OPPO/ColorOS16: root IME phải tính cả captionBar (nút hide/switch), không chỉ navigationBars. Password có thể chuyển OEM securekeyboard; không tắt để ép kiểm thử. Installer phải chọn continue→acknowledge→still install, tránh nút取消安装 và ads. Nếu tạm giữ máy sáng bằngsvc power stayon, ghi giá trị cũ và khôi phục cuối lượt.

## Release cá nhân đã được yêu cầu
- Bản dùng hằng ngày hiện tại0.5.1 release, khóa riêng trong .signing (gitignored, DPAPI). Chứng thư công khai docs/release-signing-certificate.json; không tạo lại khóa hoặc đưa secrets vào source/Git/APK.
- Build/test/lint release, ký bằng scripts/sign-personal-release.ps1; package-personal-release.py xác minh APK trên OPPO. Debug→release migration đã xong; cập nhật tiếp dùng cùng khóa release, không debug key/uninstall/UTP. Không publish nếu chưa được yêu cầu.
