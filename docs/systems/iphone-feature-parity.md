# Đối chiếu tính năng trong ảnh người dùng — 2026-12-05

Ưu tiên hiện tại: ngoại hình. Không tự triển khai toàn bộ tính năng tham khảo trong cùng lượt; không hiển thị công tắc giả. Ảnh gốc được giữ trong `docs/references/ios-*.png`.

| Nhóm nhìn thấy | Hiện trạng Luma | Tiêu chí nghiệm thu tiếp |
|---|---|---|
| Bố cục alpha/số/symbols | Có; đang bám ảnh mới | Đồng bộ theme, case và context khi so ảnh; đúng Return/icon/spacing/footer, không méo theo độ phân giải |
| Character Preview | Có | Bật/tắt thực, popup đúng hình; password không preview |
| Sound/Haptic | Có | Công tắc độc lập, lưu lại, xác nhận phản hồi thực trên Redmi |
| Auto-Capitalization/Caps Lock | Có logic | Thêm Enable Caps Lock; tắt phải chặn double-tap khóa hoa |
| “.” Shortcut | Có | Đúng hai Space, thời gian/undo và loại trừ trường nhạy cảm |
| Menu giữ globe/emoji | Chưa giống ảnh | Menu nổi Settings/Emoji/ngôn ngữ và ba chế độ một tay, không dùng số ngôn ngữ giả |
| Text Replacement | Chưa có | CRUD shortcut→phrase cục bộ, đúng ranh giới từ, Delete hoàn tác, không password |
| Predictive Text | Có candidate thật cho Pinyin/Kana/vuốt; chưa next-word prediction | Bổ sung dự đoán câu, corpus benchmark, không lấy dữ liệu password |
| Auto-Correction/Check Spelling | Chưa có | Corpus/licence + benchmark, sửa có undo, ba tùy chọn tác động riêng |
| Smart Punctuation | Chưa có | Dấu ngoặc/gạch theo ngữ cảnh, không phá URL/email/code, có toggle |
| Show Math Results | Chưa có | Parser offline với giới hạn, không eval mã; gợi ý kết quả và chèn được, không thu thập nội dung |
| Slide to Type/Delete Slide Word | Có DTW+wordfreq và xóa từ; Redmi Hello/Chào đã qua | Cần corpus độ chính xác/hiệu năng, không coi vài mẫu là ngang iPhone |
| Emoji/Stickers/Dictation | Emoji có; sticker/voice chưa | Sticker qua commitContent khi editor hỗ trợ; mic chỉ hiện khi đã có triển khai phù hợp quyền riêng tư |

## Phụ thuộc và phạm vi
Text Replacement và menu nổi có thể làm trước từ điển. Suggestion bar phụ thuộc nguồn từ, xếp hạng và quản lý composition; không vẽ ba từ giả chỉ để giống ảnh. Autocorrect, spelling và glide phụ thuộc corpus và tập đo chất lượng riêng. Math/punctuation có thể chạy cục bộ, nhưng cần policy loại trừ trường nhạy cảm và undo trước UI.

Thanh Aa/checklist/table/attachment là của ứng dụng Notes. Không đưa chúng vào IME. “Keyboards 2” phải là số ngôn ngữ thực được bật, không chép số 2 từ ảnh. Microphone cần triển khai thực; chưa thêm nút không hoạt động.
