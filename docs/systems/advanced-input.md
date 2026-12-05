# Các chức năng nâng cao — phân tích trước triển khai

Các mục này vẫn là yêu cầu dự án. Sau cổng kiểm thử IME chạy thật, đã tích hợp bước đầu vuốt/Pinyin/Kana/viết tay; chưa nghiệm thu chất lượng ngang iPhone/Gboard.

## Gợi ý, sửa lỗi và dự đoán
Phương án ưu tiên offline: corpus tiếng Việt/Anh có licence cho phân phối, lexicon tần suất + trie/FST, sửa lỗi theo khoảng cách phím và ngữ cảnh, bộ bigram/trigram. Cần corpus đánh giá gõ nhầm và false corrections; cho phép hoàn tác autocorrect bằng Delete và tắt sửa trong email/URL/password/code.

Chi phí: nếu tự dựng từ dữ liệu mở thì không có phí dịch vụ mỗi lần gõ, nhưng cần thời gian rà soát nguồn/licence, làm sạch dữ liệu, benchmark và tối ưu bộ nhớ. Dùng model offline tăng kích thước APK và CPU; chưa chọn model nên chưa thể báo dung lượng hay tốc độ. Không sử dụng corpus/từ điển iPhone/Gboard không có quyền phân phối.

Nếu dùng API đám mây thì phát sinh giá theo nhà cung cấp, độ trễ mạng và việc gửi nội dung gõ; không phù hợp nguyên tắc hiện tại. Không triển khai API cloud hoặc chi phí trả phí ngầm.

## Glide Typing
Đã có decoder hình học DTW + endpoint/frequency, từ điển wordfreq3.1.1 đóng gói cho vi/en/ru/de/fr/es/pt/it (tối đa20.000 từ/ngôn ngữ khi load). Đường chạm và giải mã trên worker, kết quả bị loại khi đổi field hoặc có phím mới. Chọn lại candidate và xóa nguyên từ chưa chấp nhận đã có; cần corpus độ chính xác và profiling thêm.

Thu stroke với sampling theo khoảng cách, không chặn tap/Space cursor. Decoder cần xử lý hình học đường đi, điểm neo, từ điển tần suất, lặp chữ và xếp hạng nhiều ứng viên. Thực hiện trên worker; cancel kết quả cũ khi input session thay đổi. Tiếng Việt cần phân tích separate accent output/word segmentation và tập kiểm thử riêng.

Chi phí dự kiến là công phát triển và dữ liệu; không có phí runtime nếu offline. Chưa đủ benchmark để hứa độ chính xác như iPhone. Không chỉ nối các chữ chạm qua rồi gọi đó là Glide.

## Giọng nói
Khảo sát `SpeechRecognizer.createOnDeviceSpeechRecognizer` và khả năng on-device trên API31+; phải kiểm tra `isOnDeviceRecognitionAvailable` trên Redmi/ROM cụ thể. Chỉ hiện chức năng khi recognizer offline khả dụng; microphone permission xin ở thời điểm bật chức năng. Không tự rơi sang recognizer mạng, không lưu audio.

Recognizer do thiết bị cung cấp có thể không cần phí API từ app nhưng tính khả dụng/ngôn ngữ phụ thuộc ROM. Giải pháp model tự đóng gói cần rà licence, kích thước, download, pin và RAM; chưa chọn nên chưa có dự toán thương mại cụ thể.

## GIF/sticker
Theo master prompt, không cần trong bản đầu. Nếu thêm sau phải chọn provider, kiểm tra điều khoản/quota/chi phí, giải thích query tìm kiếm gửi đi và dùng `InputConnection.commitContent` khi editor hỗ trợ. Không có tích hợp giả hoặc endpoint chưa được chấp thuận.
