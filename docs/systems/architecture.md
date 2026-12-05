# Kiến trúc

- `engine`: bộ gõ không phụ thuộc Android; state là raw keystrokes, render lại khi backspace để hoàn tác thao tác dấu.
- `ime`: `InputMethodService`, EditorInfo policy và InputConnection. Composition chỉ sở hữu phần đang gõ; bỏ buffer khi selection rời vùng composing, không sửa từ đã xác nhận.
- `ui`: Custom View vẽ phím, hitbox theo hàng, pointer ID, hủy trên ACTION_CANCEL; delay long-press và delete repeat bằng main Handler, không IO trong onDraw/touch.
- `settings`: DataStore singleton cấp application và Compose Foundation. Preferences phát qua Flow; IME giữ snapshot trên main.
- `emoji`: dữ liệu cục bộ, không lấy văn bản từ editor để tìm kiếm.

## Quyền riêng tư
Không INTERNET, không RECORD_AUDIO trong bản đầu, không service truy cập Accessibility. Không logs nội dung gõ. Ô password/PIN: không composition tiếng Việt, không suggestions/preview/emoji/auto-case/double-space.
No-personalized-learning: không lưu recent emoji. Không backup dữ liệu.

## Các chức năng cần R&D riêng
Glide và autocorrect chất lượng cao cần corpus/licence/benchmarks, không thể lấy engine Apple. Dự kiến offline; không tự dùng dịch vụ trả phí. Giọng nói: thử `SpeechRecognizer` on-device API31+, chỉ hỗ trợ nếu recognizer có sẵn; xin quyền mic khi người dùng chọn, báo rõ khả năng offline. GIF trực tuyến hoãn theo master.

## Tài liệu gốc
- https://developer.android.com/develop/ui/views/touch-and-input/creating-input-method
- https://developer.android.com/reference/android/view/inputmethod/InputConnection
- https://developer.android.com/topic/libraries/architecture/datastore
- https://support.apple.com/guide/iphone/type-with-the-onscreen-keyboard-iph3c50f96e/ios
