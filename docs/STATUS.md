# Luma 0.6.2/code17 — gõ không gạch chân, chạm thông minh, bảng nhớ tạm mới; đã cài Redmi
Ngày 2026-12-06. Chưa commit/push. APK outputs/LumaKeyboard-0.6.2-release.apk SHA 6a7da772bad32dec4e8bd920eacade9b5868eb848136d771bd07267b2b6285c6, khóa release, install -r Redmi, giữ dữ liệu. Gồm cả phần Bare Browser/thanh trên của phiên chính tại thời điểm build.

## Đã có trong 0.6.1
- Gõ không composing (directWrite + rewriteBefore), ô raw TYPE_NULL gõ Telex bằng key event (phiên underline-fix). Native Gõ thử: không gạch chân.
- Trình duyệt: thanh địa chỉ báo inputType 0x80011/imeOptions 0x12000002 (Brave, Chrome). `EditorPolicy.vietnameseInUrl`, `InputSession.urlLiteral` (tên miền/đường dẫn giữ nguyên), `restoreForeign` + `VietnameseSpelling` (từ không phải âm tiết Việt về phím gốc khi cách/dấu URL — hiện CHỈ ô URL), bỏ qua inline autocomplete. Native Brave + Chrome: chào bạn, người việt, google, facebook đều đúng.
- Thanh trên: Dịch/Clipboard/Voice/Viết tay thành nhóm icon cố định mép phải thanh gợi ý (42dp/nút); quả cầu ở dưới (dọc góc trái, ngang đầu hàng dưới). Bỏ chữ "Telex" trên thanh.
- Chạm phím thông minh kiểu iOS (phiên underline-fix, docs/systems/smart-touch.md) — chưa thử tay.
- Cài đặt: "Tự động viết hoa đầu câu" (đã có, đổi tên cho rõ), "Rung khi gõ"/"Cường độ rung" thay "Cảm ứng".
- 152/152 unit, assembleRelease + lintRelease 0 lỗi.

- Thanh trên 2 trường hợp: tắt Dải gợi ý → hàng nút chia đều; bật → nút lưới 4 ô (kiểu SwiftKey/iOS 26) cuối phải, bấm mở hàng nút + ✕, gõ tự thu. Vạch ngăn gợi ý cố định.
- Theme "Kiểu iOS 26" (mặc định bật): bo góc trên, phím bo tròn đồng màu không bóng, cách trống, Return ↵ xám, blur nếu máy hỗ trợ. Native sáng/tối đã chụp; theme máy trả về Tự động.
- Ngang iOS 26: quả cầu ở lề trái ngang hàng dưới, hàng dưới 123·emoji·cách·↵ (ảnh Luma-0.6.1-landscape-ios26.png).
- Độ nhạy: IME gõ nhanh 0 jank, p99 6ms @120Hz; cache Vibrator/AudioManager.
- 153/153 unit, build + lint 0 lỗi.

- Sau push 25f6a40 (chưa commit): rà Cài đặt (xem trước chữ/emoji, rung/âm thử, bỏ trùng, đổi tên) + Dấu câu thông minh. 155 unit/build/lint đạt. APK mới đã cài Redmi; native Giao diện thấy mẫu chữ và hàng emoji (Luma-0.6.1-settings-preview.png). OPPO: user tự cài 0.6.1 bản trước.

- Bảng nhớ tạm làm lại: thẻ 2 cột, icon ghim/xóa vector, ghim lên đầu, xóa tất cả cần chạm 2 lần, cao bằng bàn phím. Native Redmi đạt; chưa xem tối/ngang. 156/156 unit, lint 0 lỗi (21 cảnh báo: thêm 3 chuỗi cứng cùng loại cũ).

## Tiếp theo
1. Theme iOS 26: đã có nền kính (tint bán trong suốt + setBackgroundBlurRadius, Redmi hỗ trợ blur), bo 4 góc, bảng dịch/clipboard/giọng nói/viết tay trong suốt theo nền. Chưa thấy native: hàng emoji gần đây (chỉ hiện khi thanh gợi ý trống và có emoji gần đây); clipboard/giọng nói/viết tay chưa chụp.
2. Chất lượng gợi ý/sửa từ như Laban + giao diện thanh gợi ý; cân nhắc mở restoreForeign cho mọi ô (sau khi có bộ đo).
3. Chưa native: trackpad trên app nhắn tin/web, smart touch mới, glide/undo với direct typing, OPPO (chưa cài 0.6.x, vẫn chờ thử SMS 0.5.1); dịch online thật khi có key.

## Lưu ý
- Redmi 7e34b69b. Helper work/qa-060.py (Gõ thử) và work/qa-061-browser.py <package> <chuỗi...> (gõ vào ô đang focus của app khác, đọc EditText). Build `.\gradlew.bat :app:assembleRelease :app:testReleaseUnitTest :app:lintRelease`, ký scripts/sign-personal-release.ps1. Khóa .signing không đưa Git.
- Repo public daitn02/luma-keyboard; Release vẫn 0.4.1.

0.6.2/code17 (phiên chính build lại sau khi phiên underline-fix xong): gồm bảng nhớ tạm mới + rà Cài đặt + Dấu câu thông minh. 156/156 unit, lint 0 lỗi, SHA 6a7da772bad32dec4e8bd920eacade9b5868eb848136d771bd07267b2b6285c6, cài Redmi, Telex native đạt. Commit local, CHƯA push (chờ user). Helper work/qa-050.py geometry có fallback khi Return xám (iOS 26).
