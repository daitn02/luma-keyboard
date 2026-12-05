# Gợi ý và cá nhân hóa trên máy — thiết kế đã được user yêu cầu

User cho phép bàn phím học thói quen (sau các bản sửa Vietnamese). Quy tắc cũ chỉ lưu từ thêm tay được thay bằng opt-in minh bạch cho dữ liệu học tự động; tuyệt đối không upload văn bản/model người dùng. Đã triển khai ở0.5.1: TypingMemory/ContextSuggestions/LearningStore, opt-in mặc định tắt.

## Mục tiêu và lát đầu
Model unigram/bigram cục bộ có giới hạn: token/từ kề/tần suất, không lưu câu thô, thời điểm gõ chi tiết, app hoặc người nhận. Gợi ý ưu tiên từ dùng thường và từ kế tiếp sau ngữ cảnh trước đó. Ngôn ngữ tách riêng; manual dictionary vẫn riêng, không xóa khi xóa dữ liệu học. Từ chưa biết cần thấy nhiều lần trước khi đề xuất, dữ liệu già giới hạn dung lượng/giảm trọng số.

Learning chỉ sau người dùng bật công tắc, có tắt tạm và xóa toàn bộ từ đã học. Không học password/sensitive/incognito, NO_SUGGESTIONS, email/URL, số hoặc token có digit/địa chỉ, clipboard/paste/voice. Chỉ dựa sự kiện gõ/chọn từ đã chốt từ IME; không đọc lại mọi nội dung ô nhập để gom lịch sử. Các lần undo/correction phải tránh củng cố từ sai. Khi disable/clear cần generation guard để job cũ không ghi/trả suggestion sau khi người dùng xóa.

## Tích hợp
Engine thuần Kotlin cho ranking/count/filter và test; store riêng DataStore, không dùng từ điển tay để giả làm học. Worker xử lý IO/model, snapshot immutable cho query, epoch theo field/language. Không thao tác IO hoặc quét corpus/history trong onDraw/onTouch. Ngữ cảnh reset khi đổi field, selection/cursor, chữ không phải từ và ngôn ngữ; chỉ giữ từ trước trong RAM.

## Kiểm chứng
Unit học/lưu/clear/opt-out/private/token filter/threshold/language/ranking/ties/undo; replay không tăng jank. Native chỉ fixture/sản phẩm tổng hợp không người nhận, không thu từ tin nhắn thực. Kiểm tra gõ nhiều lần thấy từ thường tăng hạng, đổi field không rò context, clear làm mất learned rank, tắt không ghi mới. Chưa coi là model chất lượng Gboard.

## Nguồn
Google mô tả Gboard dùng cá nhân hóa/training trên thiết bị, kèm federated learning có gửi phần model học được để tổng hợp ở server (không gửi text gõ thô cho quy trình đó). Luma chọn cục bộ, không triển khai federated uploads.
https://support.google.com/gboard/answer/12373137?hl=en
https://research.google/blog/improving-gboard-language-models-via-private-federated-analytics/

Kiểm chứng0.5.1:120unit tổng đạt,4tests cho model/privacy/context/ranking/store/epoch. Native0.5.0: lumina lặp3lần→1từ qua mở lạiapp→gợiýLumina khiLum→clear0từ, restoredOFF. Bản cuối decodeflow trên Default, writebatch250ms tốiđa32events/kênh128, DataStore epoch lọc lại nguyên tử. Nativekhôngbenchmarkhistory lớn hoặc chất lượnghuman. GõCJK/những bố cục chưa có glideTag hiệnkhônghọc; model ngữ cảnh chỉđược dùng ở các ngôn ngữ có corpus, không coi toàn19bố cục đã cóprediction.
