# Luma 0.6.12/code27 — 4 nền động mới + sửa kẹt phím, đã phát hành
Ngày 2026-12-16. Repo C:\DU AN CODE\LumaKeyboard. Đã push main (71ff1ca); GitHub Release v0.6.12 là Latest (tag tại 71ff1ca), kèm APK + .sha256, tải lại xác minh SHA khớp trước khi công khai: https://github.com/daitn02/luma-keyboard/releases/tag/v0.6.12 . Giữ v0.6.11/v0.6.10.

## Đã làm
- Nền dưới phím thêm: Hoa anh đào, Tuyết rơi, Bầu trời sao, Bong bóng (tổng 9 kiểu). AmbientField pool hạt chung + sao băng + vỡ bóng; AmbientLayer vẽ. Chi tiết docs/systems/rgb-lighting.md.
- Lỗi TikTok (nút xóa/cách không ăn tới khi vào lại ô): sửa kẹt hàng đợi phím sau Space khi tự sửa lỗi bị thay thế bởi cú vuốt (ime/PendingKeyGate.kt, timeout 1.5 s). Thêm dump chẩn đoán không chứa nội dung gõ.
- Test 222: 0 lỗi, 1 skip; lintRelease 0 lỗi. APK outputs/LumaKeyboard-0.6.12-release.apk SHA256 a581eaf1642ca5bf9ec7c1b3e96db1ef7af0810ba145263e9569a9209610c2c6, ký khóa release cũ, đã install -r trên OPPO (firstInstallTime giữ, Luma mặc định, đã trả RGB "Sóng lan khi gõ"). Redmi chưa cài (không cắm).
- OPPO đo 4 nền mới sau tối ưu (cánh hoa bitmap vẽ sẵn, bớt quầng sao): 30 FPS, khung p95 rảnh 11.7–13.3ms, gõ nhanh max ≤14.7ms, janky ≤1 (tắt hiệu ứng: max 12.8ms). Ảnh/metrics outputs/ambient-0.6.12/ (oppo-opt-*).

## Chưa làm / giới hạn
- Lỗi TikTok đã bắt được trên OPPO: do popup rỗng trong suốt của TikTok nằm đè trên cửa sổ bàn phím (y 1895–2159), không phải Luma (dump + dumpsys input; user xác nhận Gboard cũng bị). Bản sửa hàng đợi phím vẫn giữ vì đó là lỗi thật khác. Chẩn đoán: `adb shell dumpsys activity service dev.luma.keyboard/.ime.LumaInputMethodService` và `adb shell dumpsys input`.
- Chưa đo pin/nhiệt nền động, chưa thử tiết kiệm pin/giảm chuyển động trên máy thật.

## Lưu ý cũ vẫn đúng
- Bug backlog 0.6.9 (vùng phím trống, vuốt Telex, Edge) chờ thông tin.
- JDK C:/Program Files/Eclipse Adoptium/jdk-17.0.20.101-hotspot; SDK C:/DevTools/android-sdk. Ký scripts/sign-personal-release.ps1; giữ .signing. Audit trước push: python work/audit-public-source.py.
