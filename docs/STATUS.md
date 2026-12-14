# Luma 0.6.9/code24 — vuốt kiểu iPhone, sửa theo góp ý FB; đã cài Redmi
Ngày 2026-12-14. Dự án chuyển sang `C:\DU AN CODE\LumaKeyboard` (clone từ GitHub; thư mục Codex cũ đã xóa; .signing, work/*.py, ảnh mẫu work/reference-attachments đã chép). Đã commit 8a6bcfa, push main, GitHub Release v0.6.9 (Latest, APK + .sha256, tải lại từ GitHub SHA khớp). Đã gỡ APK + .sha256 của v0.6.8 trên Releases (bản local vẫn ở outputs/).
APK outputs/LumaKeyboard-0.6.9-release.apk SHA ca1531207f337dbe87499b783d36076efbf140b50cf195e246cc5b7f27703b03, khóa release, install -r Redmi (firstInstallTime giữ, Luma là bàn phím mặc định trên Redmi).
176 unit (1 skip), lint 0 lỗi / 22 cảnh báo (trước 21 — chưa xem cảnh báo mới).

## Mới trong 0.6.9
- Vuốt có dấu Telex kiểu iPhone (bóng = b·o·n·g·s, người = n·g·u·o·i·w·f) + vuốt cả cụm từ (assets/glide/vi-phrases.txt, 296 cụm). GlideDecoder.keyPaths/phrases; lọc độ dài nét trước DTW. Benchmark JVM (GlideBenchmarkTest → app/build/glide-benchmark.txt): kiểu iPhone top1 18.7%→87.5%, kiểu cũ giữ 68%, cụm 0%→94.9%/98.4%. ~11–14 ms/nét trên PC (cũ ~4–8) — cần đo trên máy.
- Telex "w" đứng riêng = ư (tw→tư); ww→w; từ tiếng Anh tự về w. Redmi Chrome đạt.
- Cài đặt › Dịch: công tắc ẩn nút 文A. Hàng dưới cùng dọc 50→40.
- Bàn phím trống (chỉ thanh gợi ý): HardwareKeyCache không discard display list nữa, rebuild() luôn invalidate(). Chưa tái hiện được lỗi gốc.

## Tiếp theo
1. Nhờ người báo thử 0.6.9: bàn phím trống, vuốt có dấu/cụm, hàng dưới.
2. Chrome/Edge "từ cuối ra phím Telex thô": không tái hiện trên Redmi+Chrome — cần thông tin người báo. Edge dùng bàn phím mặc định của máy: chưa kiểm (Redmi không có Edge).
3. Thử tay vuốt trên máy (adb không mô phỏng được nét vuốt); đo thời gian decode trên máy.
4. Chờ user quyết: học độ lệch chạm riêng từng người (như iOS); tablet; "chuyển số→chữ" (cần hỏi lại).

## Lưu ý
- Redmi 7e34b69b. adb: C:/DevTools/android-sdk/platform-tools/adb.exe (helper work/qa-050.py dùng đường này). Git Bash đổi đường /data/... → dùng MSYS_NO_PATHCONV=1.
- Build `.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease :app:lintRelease`, ký `scripts/sign-personal-release.ps1` (SDK mặc định C:/DevTools/android-sdk). Khóa .signing không đưa Git.
- Repo public daitn02/luma-keyboard; Release mới nhất v0.6.9. Máy này đặt git user.name/email cục bộ cho repo = daitn02 + noreply.
