# Đèn RGB — lớp hiển thị độc lập

Yêu cầu ngày 2026-12-14: thêm đèn RGB lấy cảm hứng từ bàn phím cơ, giữ nguyên các chức năng gõ hiện tại. RGB mặc định tắt. Mở trong **Giao diện → Đèn RGB 7 màu**.

## Hiệu ứng và thuật toán

- Cầu vồng tĩnh: sắc độ theo tọa độ phím.
- Sóng cầu vồng: dịch sắc độ theo tọa độ và pha thời gian.
- Đổi màu: tất cả phím dùng chung pha màu.
- Nhịp thở: cường độ biến thiên cosine chậm.
- Sáng theo phím: ánh sáng tại phím vừa chạm, suy giảm theo bình phương thời gian còn lại.
- Sóng lan khi gõ: vành sáng mở rộng theo khoảng cách và tuổi của lần chạm, suy giảm dần.

Chuyển HSV sang màu sRGB 8-bit; độ sáng điều khiển alpha. Tốc độ có 5 mức. Nhịp thở và hai kiểu phản hồi cho chọn cầu vồng hoặc 7 tông màu. Mã Kotlin/Canvas được viết độc lập, không nhúng hay sao chép firmware QMK.

## Cách ly khỏi chức năng gõ

`RgbLightEngine` chỉ giữ vòng đệm tối đa 16 tọa độ/thời điểm tạm thời, không giữ ký tự, mã phím hay nội dung gõ; không có file/network/editor access. Không tạo pulse trong ô nhạy cảm/mật khẩu. Xóa pulse khi ẩn, reset hoặc đổi kích thước.

`RgbLightLayer` vẽ ba nét viền sau các mặt phím đã cache. Không đổi chữ, nền phím, nhãn Enter, vị trí/kích thước phím, hitbox, decoder, IME, voice hoặc glide. Không blur, tạo bitmap hay làm bẩn cache mặt phím trong mỗi khung đèn. Lịch vẽ cách nhau ít nhất 32ms, chỉ khi View hiện và hiệu ứng cần chuyển động. Đèn tĩnh và hiệu ứng chạm đã hết không lặp khung.

Tắt/ẩn/detach sẽ gỡ callback và receiver tiết kiệm pin. Khi Android tắt animation hoặc bật tiết kiệm pin, dùng màu tĩnh. DataStore dùng khóa JSON `rgbLighting` riêng; thao tác chỉnh RGB chỉ sửa khóa này. Dữ liệu hỏng/hiệu ứng không biết trả về mặc định tắt.

Preview trong Cài đặt dùng chính `IosKeyboardView`, nhận tọa độ để thử ánh sáng và không kích hoạt phím. Không gọi vào ô nhập.

## Kiểm chứng

- Model: chu kỳ, hue, tốc độ, độ sáng, ripple/fade, buffer tối đa, fallback không chuyển động.
- Integration: bật đèn có đổi viền; OFF→ON→OFF khôi phục bitmap chính xác cả sáng/tối; tâm chữ, bounds và callback gõ giữ nguyên; ngang và API26; lưu RGB không đổi tùy chọn khác; preview không nhập chữ.
- Lifecycle Robolectric: dừng khi tắt/ẩn cửa sổ/View/detach; idle không vẽ liên tục; tiết kiệm pin dừng và thoát chế độ thì chạy lại. Fixture điều khiển riêng tín hiệu windowVisibility vì Robolectric API35 giữ GONE dù Activity.visible(); attachment/isShown/scheduler vẫn thật.
- Ảnh PC dựng bằng Android native graphics trong test: `app/build/rgb-lighting/rgb-light.png` và `rgb-dark.png`. Đây không phải ảnh chụp điện thoại.
- Máy thật: chờ người dùng rảnh. Chưa xác nhận độ mượt, nhiệt độ, hao pin hay hiệu năng RGB trên Redmi/OPPO. Không dùng kết quả JVM để kết luận các mục này.

## Nguồn tham khảo

Đã đọc ngày 2026-12-14, dùng để tìm hiểu nguyên lý:

- [QMK RGB Matrix](https://docs.qmk.fm/features/rgb_matrix)
- [Cycle left/right](https://raw.githubusercontent.com/qmk/qmk_firmware/master/quantum/rgb_matrix/animations/cycle_left_right_anim.h)
- [Cycle all](https://raw.githubusercontent.com/qmk/qmk_firmware/master/quantum/rgb_matrix/animations/cycle_all_anim.h)
- [Breathing](https://raw.githubusercontent.com/qmk/qmk_firmware/master/quantum/rgb_matrix/animations/breathing_anim.h)
- [Solid splash](https://raw.githubusercontent.com/qmk/qmk_firmware/master/quantum/rgb_matrix/animations/solid_splash_anim.h)

## Nền động dưới phím (0.6.11, 2026-12-15)

Năm kiểu `RgbEffect` có `ambient=true` (Khói màu, Cá koi, Gợn nước, Cực quang, Đom đóm), chọn ở cùng màn hình (nhóm "NỀN DƯỚI PHÍM"). Khi bật, lớp viền `RgbLightLayer` không chạy; `IosKeyboardView` vẽ `AmbientLayer` ngay sau nền và vẽ mặt phím trong suốt (alpha 150 tối/168 sáng) với viền sáng mảnh, nên cảnh hiện dưới lớp kính. Cache RenderNode mặt phím tự ghi lại vì cờ phụ thuộc preferences.

- `AmbientField`: mô phỏng thuần Kotlin (đơn vị: chiều cao = 1). Vòng đệm tối đa 12 lần chạm (chỉ tọa độ/tuổi), 24 luồng khói phụt ra từ chỗ chạm, 14 cụm khói trôi theo trường sin, 5 cá koi (đầu + xương sống follow-the-leader, lang thang, tránh mép/nhau, giật mình bỏ chạy khi chạm), 26 đom đóm. Bước thời gian kẹp 0.1 s; tốc độ chỉ đổi đồng hồ cảnh, phản hồi chạm dùng thời gian thật.
- `AmbientLayer`: sprite ALPHA_8 tô màu theo paint (cộng màu ADD ở nền tối), không cấp phát mỗi khung. Nhịp `Choreographer.FrameCallback` canh vsync: 30 FPS (API 29+), 20 FPS khi không có cache phần cứng. Chỉ chạy khi attached + shown + window VISIBLE; tiết kiệm pin hoặc tắt animation → hình tĩnh, bỏ phản hồi chạm. Ô mật khẩu/không học: không phản hồi chạm.
- `KoiArt`: mỗi giống koi được vẽ thủ tục một lần thành texture (thân thon, đổ bóng hình trụ, vảy mờ, mảng màu viền mềm, mắt có điểm sáng, râu, vây lưng, đuôi có tia), mỗi khung uốn bằng `drawBitmapMesh` 16 cột; bóng đáy hồ dùng cùng mesh + ColorFilter; vây ngực/bụng là sprite riêng. Không tài sản ngoài; ảnh tham khảo user gửi chỉ dùng để quan sát tỷ lệ.
- Kiểm chứng: AmbientFieldTest/AmbientLayerTest; máy Redmi xem STATUS và outputs/ambient-0.6.11/metrics.json.

## Thêm 4 nền (0.6.12, 2026-12-16)
- SAKURA, SNOW, STARS, BUBBLES dùng chung pool hạt `part*` (PARTS=72; mỗi cảnh dùng `partCount`), `partDepth` cho thị sai.
- Hoa anh đào: Path cánh có khía, lật 3D bằng scale theo cos góc lật, mặt sau hồng đậm hơn; chạm → đẩy hướng tâm + xoay nhanh, tắt dần.
- Tuyết: bông xa 1 chấm, bông gần thêm quầng; nền xanh lạnh để thấy cả giao diện sáng; chạm → xoáy tiếp tuyến.
- Bầu trời sao: nền đêm ở cả hai giao diện, tinh vân + dải ngân hà, sao sáng có chữ thập; sao băng 6 slot, tự xuất hiện 3.5–8.5 s, chạm bắn thêm.
- Bong bóng: viền ngũ sắc theo `tint`, đốm sáng phản chiếu; chạm làm vỡ (vòng + giọt, 10 slot) và thổi 2 bóng nhỏ.
