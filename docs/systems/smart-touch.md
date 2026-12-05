# Chạm phím thông minh — 0.4.0

Mục tiêu là giải mã ký tự tại ranh giới hai phím bằng tọa độ chạm và ngữ cảnh từ đang soạn, độc lập với gợi ý/tự sửa từ. Đây là triển khai riêng, không khẳng định biết thuật toán iOS hiện hành.

## Mô hình và giới hạn
NextKeyModel dùng tổng trọng số tần suất của các từ có tiền tố phù hợp trong corpus offline (~20 nghìn từ/ngôn ngữ). Chuỗi đã sắp xếp và prefix sums cho phép tìm khối lượng bằng binary search; không dựng trie lớn. Telex/VNI thử từng chữ qua VietnameseComposer.render để dấu và biến âm không bị coi như ký tự Latin thường. Worker nhận snapshot raw/language/epoch, hủy khi đổi ngữ cảnh, không IPC đọc editor hoặc học lịch sử gõ.

TouchDecoder kết hợp khoảng cách Gaussian và log xác suất có giới hạn. Bảo vệ vùng tâm ±30% chiều rộng/cao; chỉ lấn tối đa18% chiều ngang/12% chiều dọc, phải hơn xác suất phím gốc1,5lần và đạt score margin0,10. Không đổi kích thước nhìn thấy. Không áp dụng phím chức năng, số, tìm emoji, password/email/URL/incognito hoặc ngôn ngữ thiếu corpus. Khi ngữ cảnh không chắc hoặc chưa có model, dùng vùng tĩnh. Vuốt ký hiệu vẫn dựa phím vật lý. Tùy chọn “Chạm phím thông minh” bật mặc định, hoạt động cả khi tắt gợi ý/tự sửa.

## Sửa dấu từ đã chốt
Sau xóa dấu cách hoặc đặt lại con trỏ, lần gõ tiếp theo có thể mở lại từ Việt ngay trước con trỏ. VietnameseComposer.restore phân tích Unicode NFC/NFD thành raw Telex/VNI có kiểm tra roundtrip. AndroidEditorPort xác minh selection, suffix và offset, rồi setComposingRegion ngay trên chữ cũ; không xóa/chèn lại. Giới hạn64ký tự, từ chối vị trí không rõ, selection, trường nhạy cảm và một số token URL/code. Xóa liên tục vẫn xóa grapheme. Ví dụ: viề → Space → Delete → s = viế.

## Kiểm chứng
97 bài JVM/Robolectric; native OPPO7 kiểm tra chạm thông minh và11 kiểm tra sửa dấu. Mô phỏng closed-loop seeded15.360 điểm chạm trên cụm từ đã chọn: Anh669→420lỗi ký tự (263cứu/14đổi nhầm), Việt507→368 (178cứu/39đổi nhầm). Chuỗi đã giải mã trước đó được hồi tiếp vào model; không dùng tiền tố đáp án. Không suy ra độ chính xác người thật hoặc ngang iOS từ mô phỏng này. JSON trong docs/qa.

## Hiệu năng
Lớp phím tĩnh ghi bằng RenderNode API29+ và chọn một trong3variant thường/Shift/Caps; header và trạng thái nhấn vẽ riêng, shadow không vẽ đè hai lần. Vô hiệu cache khi geometry/prefs/policy/config đổi; candidate-only update không ghi lại body. Canvas software/API26, cursor mode và các panel khác dùng đường vẽ trực tiếp. Không cache văn bản editor. Debug probe chỉ đếm/timing, release no-op. Bài API26 kiểm tra dựng/vẽ/gõ sau đổi candidate/theme; máy thật kiểm tra glyph và trạng thái nhấn.

## Nguồn nghiên cứu
- [Fowler et al., CHI2015 — smart touch keyboard và closed-loop evaluation](https://research.google/pubs/effects-of-language-modeling-and-its-personalization-on-touchscreen-typing-performance/)
- [Google Research — Spatial Model Personalization in Gboard](https://research.google/pubs/spatial-model-personalization-in-gboard/)
- [Android RenderNode](https://developer.android.com/reference/android/graphics/RenderNode)
- [Android FrameMetrics](https://developer.android.com/reference/android/view/FrameMetrics)

Nguồn mô tả nguyên lý/đo lường; tham số và giới hạn ở đây là quyết định của Luma. Chưa dùng cá nhân hóa vị trí chạm hoặc thu thập dữ liệu gõ.
