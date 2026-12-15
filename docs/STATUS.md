# Luma 0.6.11/code26 — nền động dưới phím, đã phát hành
Ngày 2026-12-15. Repo C:\DU AN CODE\LumaKeyboard. Source đã push main (33e2bac); GitHub Release v0.6.11 là Latest (tag tại 33e2bac), kèm APK + .sha256, đã tải lại xác minh SHA khớp trước khi công khai: https://github.com/daitn02/luma-keyboard/releases/tag/v0.6.11 . Giữ Release v0.6.10.

## Đã làm
- 5 kiểu "NỀN DƯỚI PHÍM" trong Giao diện → Đèn RGB và nền động (chung enum RgbEffect, khóa DataStore rgbLighting): Khói màu (chạm → khói lan + sáng dưới kính), Cá koi (5 giống, texture tự vẽ thủ tục, uốn bằng drawBitmapMesh, bóng đổ, vây vẫy, lá sen), Gợn nước, Cực quang (4 màn màu), Đom đóm. Phím chuyển kính mờ trong suốt khi bật.
- Code: ui/rgb/AmbientField.kt (mô phỏng thuần), AmbientLayer.kt (vẽ + vòng đời + nhịp Choreographer 30 FPS), KoiArt.kt; tích hợp IosKeyboardView, SettingsActivity. Chi tiết docs/systems/rgb-lighting.md.
- Test: AmbientFieldTest, AmbientLayerTest (19 test). Toàn bộ 209: 0 lỗi, 1 skip. lintRelease 0 lỗi/21 cảnh báo.
- APK outputs/LumaKeyboard-0.6.11-release.apk SHA256 ae02ca1fc3b5e5ac235f256425e1db228abab162e34d1cf9887d17336cd93f99, ký khóa release cũ (cert 5a190eaa…). Bản cuối đã cài OPPO và Redmi (install -r thành công, firstInstallTime giữ, Luma vẫn mặc định. Máy đang để kiểu Cá koi độ sáng 100% (user tự chọn).
- Đo máy (work/qa-ambient.py, framestats cửa sổ InputMethod): rảnh 30.0 FPS mọi kiểu, khung p95 ≤15ms; gõ 18–23 phím/s max ≤14.7ms, janky 0–1. Ảnh + metrics.json: outputs/ambient-0.6.11/.

- Lượt 2: đom đóm sáng rõ ở giao diện sáng, cực quang ngang liền mạch. Đã thử Redmi tối (5 kiểu) và ngang (khói/koi/cực quang): 30 FPS, gõ nhanh max ≤15.2ms. Ảnh dark-*/land-*/light2-* + metrics*.json trong outputs/ambient-0.6.11/. Máy đã khôi phục sáng/xoay tự động/Luma mặc định/Cá koi.

- Lượt 3: koi điềm tĩnh khi gõ (chỉ con gần nhất tránh nhẹ, hồi 3 s, gõ đều thì quen); tối ưu cực quang/hồ koi. OPPO PLG110: 30 FPS, gõ 25–28 phím/s max ≤15.4ms, janky ≤1. Ảnh oppo-* trong outputs/ambient-0.6.11/. OPPO đã trả về RGB "Sóng lan khi gõ".

## Chưa làm / giới hạn
- Chưa đo pin/nhiệt, chưa thử tiết kiệm pin/giảm chuyển động trên máy thật (chỉ Robolectric).
- gfxinfo "Total frames" của tiến trình đếm gấp đôi; dùng framestats theo cửa sổ.

## Lưu ý cũ vẫn đúng
- QA RGB viền máy thật chưa làm; bug backlog 0.6.9 (vùng phím trống, vuốt Telex, Edge) chờ thông tin.
- JDK C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot; SDK C:/DevTools/android-sdk. Ký scripts/sign-personal-release.ps1; giữ .signing.
