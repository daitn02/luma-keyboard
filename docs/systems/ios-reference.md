# Chuẩn giao diện từ ảnh người dùng — 2026-12-05

Nguồn: `docs/references/ios-keyboard-user.png`, ảnh người dùng cung cấp; chỉ dùng đối chiếu, không đóng gói làm tài sản giao diện trong app.

## Đo theo vùng bàn phím
- Vùng màn hình khoảng x=250..548 (298px), quy đổi về chiều ngang iPhone 375pt để đặt tỷ lệ, không phụ thuộc pixel của Redmi.
- Hàng chữ cách nhau khoảng 43px → 54pt. Mặt phím khoảng 34px → 42pt, gap dọc khoảng 12pt mỗi hàng.
- Hàng đầu 10 ô bằng nhau; hàng thứ hai lệch 0.5 ô mỗi bên.
- Hàng Shift/Delete: mỗi function 1.25 ô, spacer 0.25 ô mỗi bên cụm 7 chữ; tổng 10 ô.
- Hàng dưới: 123=1.25 ô, emoji=1.25 ô, space=5 ô, return=2.5 ô.
- Nền sáng xấp xỉ #D1D4DB, function trung tính xanh xám, chữ đen và phím trắng.
- Footer cao hơn bản hiện tại, globe cách cạnh khoảng 40pt. Không vẽ home indicator giả vì Android tự quản lý cử chỉ hệ thống.
- Chữ thường trong ảnh là ngữ cảnh đang soạn tin; kiểm tra so sánh bằng cùng ngữ cảnh, giữ auto-cap khi đầu câu.

## Phạm vi
Thanh Photos/App Store phía trên là giao diện Messages, không thuộc IME. Không tái tạo thành toolbar bàn phím.
Microphone trong ảnh tương ứng tính năng giọng nói chưa triển khai; không thêm nút giả. Giữ mục giọng nói trong ROADMAP và ghi rõ phần chưa khớp.
Không lấy SF Pro hay hình emoji Apple; dùng font mở được cấp phép để tránh kiểu chữ thay đổi theo font ROM Xiaomi.

## Bổ sung từ loạt ảnh mới
Ưu tiên phong cách bộ ảnh Notes/Settings mới nhất: phím chức năng sáng gần phím thường, Return dạng icon ↵. Ảnh Messages đầu dùng để đo tỷ lệ, không giữ màu function xám đậm của đời cũ. Sắc tím trong video áp lên toàn màn hình/camera; dùng nền sáng trung tính, không tô tím nguyên RGB của video.
Tất cả kích thước portrait được scale theo chiều ngang chuẩn 375pt, với giới hạn cho tablet; font Inter 400/SIL-OFL được đóng gói kèm giấy phép xem trong app. Bộ ảnh Notes không yêu cầu sao chép thanh công cụ của Notes.

## Cập nhật theo phản hồi cuối 0.4
- Điện thoại xoay ngang: bỏ giới hạn620dp; hàng phím dùng hết bề ngang. Cửa sổ IME cho phép display cutout, root API30+ không dùng cutout ngang làm padding nhưng giữ navigation/caption. API26–29 vẫn dùng insets an toàn gộp; tablet giữ giới hạn620dp. OPPO hai hướng xoay7/7 checks, mặt phím từ x10 đến2343 trên màn2354px.
- Emoji: thanh nhóm44dp, mỗi mục ít nhất44dp, cuộn ngang khi thiếu chỗ. Mười nhóm Unicode, highlight nhóm đang chọn, nhãn accessibility tiếng Việt và trạng thái selected. Thanh nhóm không nhập gì vào editor; chọn emoji/xóa vẫn theo grapheme. Tìm kiếm toàn bộ kho và ABC riêng. Chưa có skin-tone picker chuyên biệt hoặc sticker/GIF.
