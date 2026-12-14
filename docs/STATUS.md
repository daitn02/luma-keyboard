# Luma 0.6.10/code25 — đã cài release RGB lên Redmi
Ngày 2026-12-14. Repo C:\DU AN CODE\LumaKeyboard. Source0.6.10 đã push main (a70dd39, docs5ab6ab3); theo yêu cầu mới đã công khai GitHub Release v0.6.10 (Latest), tag tại5ab6ab3, kèm APK/SHA256. Đã tải lại xác minh SHA khớp trước khi công khai và xóa Release cũ; danh sách hiện chỉ còn v0.6.10. Giữ tag cũ và lịch sử source.

## Đã làm
- RGB mặc định tắt: 6 hiệu ứng (tĩnh/sóng/đổi màu/thở/theo phím/sóng lan), sáng/tốc độ/cầu vồng/7 màu; Giao diện → Đèn RGB 7 màu, preview chạm thử không nhập chữ.
- Lớp viền Canvas riêng, không đổi engine/IME/voice/glide/hitbox/chữ/nền phím. DataStore chỉ chỉnh khóa RGB riêng. QMK chỉ tham khảo nguyên lý; Kotlin viết độc lập.
- Build release + 190 test: 189 đạt, 1 skip; lint 0 lỗi/22 cảnh báo. 14 test mới: model/persistence/render/bounds/callback/OFF→ON→OFF/API26/ngang/lifecycle/power saver.
- Ảnh PC đã xem: outputs/Luma-0.6.10-rgb-light-pc.png và rgb-dark-pc.png. Không phải ảnh điện thoại.
- APK outputs/LumaKeyboard-0.6.10-release.apk + .sha256, đã ký khóa release cũ; version25/0.6.10, non-debug, arm64-v8a + x86_64.
- SHA256 212aea884a98a966ff114d37a8af8f48501d25f42837771be36e112ba9787142.
- Cert SHA256 5a190eaa03bf8369d22449b47c01879d23764bf445da338a8148e0d6c403f9e8.
- Release: https://github.com/daitn02/luma-keyboard/releases/tag/v0.6.10 . Đã xóa 7 Release cũ hiện diện (v0.6.3–v0.6.9) cùng asset; v0.4.1 không còn trong API khi bắt đầu dọn. Không xóa file local, tag hoặc lịch sử Git.

## Chờ thử máy
- User yêu cầu cài Redmi sau khi APK xong: install -r thành công trên 7e34b69b; xác minh version25/0.6.10/non-debug, firstInstallTime giữ 2026-12-05 11:21:56; Luma vẫn là IME mặc định. Chưa bật RGB/thử giao diện hoặc đo độ mượt/pin/nhiệt trên máy.
- Khi user rảnh: thử RGB sáng/tối/dọc/ngang/preview, tắt mở, ẩn/hiện, tiết kiệm pin/giảm animation, profile typing/idle. Không gỡ app hoặc đổi bàn phím bảo mật OEM.
- Test lifecycle có fixture windowVisibility riêng vì Robolectric API35 giữ GONE; production vẫn kiểm đủ attached/isShown/windowVisibility.

## Bug/backlog cũ0.6.9
- Vùng phím trống: đã sửa cache/invalidate nhưng chưa tái hiện lỗi gốc; chờ người báo xác nhận.
- Vuốt Telex/cụm: JVM tốt hơn, cần thử tay và đo thời gian trên máy.
- Edge/Chrome Telex thô/cuối từ và Edge đổi IME: chưa tái hiện đầy đủ, cần thông tin người báo.

## Lưu ý
- docs/systems/rgb-lighting.md ghi kiến trúc, thuật toán, nguồn QMK và giới hạn kiểm chứng.
- JDK C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot; SDK C:/DevTools/android-sdk (local.properties đã sửa).
- Build .\gradlew.bat :app:assembleRelease :app:testReleaseUnitTest :app:lintRelease; ký scripts/sign-personal-release.ps1. Giữ .signing, không tạo khóa mới/đưa vào Git.
- work/qa-050.py có thể đọc XML cũ nếu uiautomator trả null root; phải kiểm stdout và độ mới trước khi dùng. Không dùng ảnh/XML cũ làm nghiệm thu.
- docs/ROADMAP.md đã có thay đổi của user trước lượt này; đã giữ lại.
