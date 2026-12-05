# Kiểm chứng Luma0.2 — 2026-12-05

## Build và kiểm tra cục bộ
`gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug` đạt,68JVM/Robolectric tests,0failure/error, lint0lỗi (cảnh báo có trong báo cáo build). DebugAPK min26/target35, versionCode2/versionName0.2.0, arm64-v8a/x86_64, chữ ký APKv2 hợp lệ.12nativeSO đều có ELFLOADalignment16KB; zipalign-P16 đạt. Chưa boot emulator/kiểm tra thực tế page16KB; host thiếu hypervisor.

## Kiểm tra Redmi
Redmi Turbo4Pro/Android16/HyperOS3. Kết quả JSON current được copy vào docs/qa bởi scripts/package_outputs.py; outputs/KIEM-THU-REDMI.txt đếm từ report, không hardcode49/30 của0.1. Các checks là thao tác ADB/quan sát trong fixture debug thuộc Luma, không phải instrumentation JUnit.

- Gõ Telex/VNI, hoàn tác dấu, English, double-space, Spacecursor, emoji/grapheme, password giả và email. Bài VNI dùng tạm VNI cụ thể rồi khôi phục danh sách ngôn ngữ người dùng, không giả định globe luôn chuyển sang VNI.
- Caps/delete-repeat/decimal/PIN giả/newline/URL/nhấn giữ nguyên âm.
- Dọc→ngang→dọc giữ text, theme SYSTEM no/yes, Pinyin你好, Nhậtこんにちは, NgaПривет, vuốtHello và Deletexóa từ.
- Preferences: numberrow123, flickq→1 một lần, phím phẩy+autospacing.
- Tự sửaHelo→Hello, Delete→Helo, tắt giữHelo, shortcutbtw→LumaPhrase. Asyncboundary queue phím khi worker chưa kịp trả advice.
- Android LumaSpellCheckerService binder: trả typo và grammarflags cho câu test công khai. Lỗi probe ban đầu do ID provider dùng dạng đầy đủ thay vì flattenedshortcomponent, đã sửa; secureprovider/enabled hệ thống được khôi phục sau probe.
- Clipboard strip/panel dán text tổng hợp; không dùng clipboard thật. PNG4×4 tổng hợp được cache, FileProvider MIME đúng và InputConnection receiver hỗ trợ image/png đọc được bytes ảnh. Syntheticentries tự xóa sau test.
- Vosk: mô hình Việt bundled SHAverify/giải nén thành công; nativeARM64Model/Recognizer nhận PCMim lặng và trả JSON. Không có TTS Việt ngoại tuyến trên Redmi nên KHÔNG coi đây là kiểm tra nhận đúng câu nói.

## Còn chờ thao tác/ma trận
Quyền micro đã được cấp; AppOps ghi nhận một phiên micro khoảng1,9giây đã kết thúc, nhưng chưa có phản hồi xác nhận câu được nhận đúng. Câu nói thật/dừng/hủy/đổi field theo ma trận vẫn chờ nghiệm thu; không tự mở mic hoặc bypass quyền để test. Start/stop/release/generationguards đã triển khai, nhưng không tick nghiệm thu micro khi chỉ kiểm tra model/PCM.
Capture screenshot cần quyền ảnh riêng và Lumađanghiện. Code xử lý full/selectedphotos Android14+; chưa cấp quyền/quét ảnh cá nhân để kiểm chứng. PNGreceiver là fixture trong app, chưa chứng minh cross-appmedia ở mọi app chat.
Thêm19phương thức không tương đương hầu hết Gboard; Nhật chưaKanji. Voice13packs, mới packViệt kiểm tra native;12packkhác tải theo thao tác riêng. Gợi ý/sửa lỗi là từ offline, grammar chỉ quy tắc nhỏ, chưa predictioncâu.
Chưa ma trận app/WebView/TalkBack/fontlớn/pin/đa hãng, cảm giác rung/âm/độ mượt hoặc so sánh định lượng iPhone. Baseline26.56%jank/p95=20ms của0.1 trước thayUI/engine không đại diện0.2.

## Các lỗi harness được phân biệt
Lượt smoke đầu có ô trống không lặp lại ở lượt kiểm tra riêng. Bài VNI cũ giả định Telex→VNI qua globe, trong khi VNI không được bật trên máy, nên nhập literalTieng61. Sửa harness chọn VNI explicit, khôi phục danh sách gốc; không thay thuật toán để che lỗi. Dấu pipe trong extra restore phải quote cho Androidshell; đã sửa và chạy lại. Không lấy report thất bại/stale để đóng gói.

## Quyền và nguồn
Không log text/audio/nét viết, không học từ mật khẩu. Dictionarymanual/clipboardopt-in là yêu cầu mới; clipboardTTL1giờ, sensitive/password/incognito bị loại. Vosk local, Internet chỉ tải model explicit; không upload âm thanh/bản chép lời. ML Kit tải/cập nhật mô hình và gửi metrics SDK Google, công bố trong app. GóiViet32MB/giải nén53MB và Apache2NOTICE/SHA đóng trong app; JNA5.18.1 chọn Apache2. InterSIL-OFL, wordfreqCC-BY-SA4 và AOSP Apache2 giữ nguyên attribution. Báo cáo0.1 lịch sử tại qa/verification-0.1.md.

## Bản vá0.2.1 — Enter xanh
Đổi nền RETURN thường sang #007AFF và icon/chữ trắng; nhấn nền #005CC8. Nhãn/biểu tượng/hành vi Enter/Search/Send/Done giữ theo EditorInfo. Build/68tests/lint0lỗi đạt. Redmi6/6 checks màu Enter/Search sáng-tối và Enter xuống dòng đúng; docs/qa/redmi-enter-0.2.1.json. Đã cài đè, khôi phục IME/nightmode;39checks ở trên là baseline0.2.0, không tuyên bố chạy lại cho bản vá chỉ màu này.
