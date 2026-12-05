# Phạm vi kiểm chứng 0.4.1

Ngày2026-12-05. Release cá nhân đã ký riêng, cài cập nhật không gỡ dữ liệu trên OPPO Find X9 Pro/Dimensity9500, Android16/ColorOS16. Không công khai serial, ảnh/log máy riêng hoặc private key.

- 99 testReleaseUnitTest đạt; assembleRelease/lintRelease đạt,0lỗi13cảnh báo.
- APK không debuggable/JNI debug, không debug fixture/replay/profiler/Compose debug tooling. Chữ ký v2/v3 và zipalign16KiB đạt; APK thiết bị khớp gói giao.
- 10 kiểm tra gõ/UI: Telex, mở lại từ Việt sau xóa dấu cách để sửa dấu, globe/English, emoji/xóa grapheme, ABC/Return, Enter sáng-tối, ngang fullwidth và gõ thật.
- 3 kiểm tra/quan sát voice: chuẩn bị model Việt offline, micro chưa hoạt động khi chưa bấm nghe, ABC quay lại gõ. Không thu câu nói mới hoặc benchmark ASR.
- Sửa ô Gõ thử cuộn đến caret khi IME mở/landscape; phiên bản theo build. Smoke sau sửa10/10 đạt.

Các lượt0.4.0 trước release đã thử vùng chạm, sửa dấu, emoji10 nhóm/tìmViệt-Anh, Pinyin/Kana/Nga, clipboard text/PNG và panel trên máy. Báo cáo máy riêng giữ cục bộ.

Chưa nghiệm thu mọi app/WebView/TalkBack/font lớn/đa hãng/pin hoặc gõ tay dài hạn. Chưa đủ tính năng/chất lượng Gboard/iPhone. Simulation không phải accuracy người thật. Chưa benchmark lại release; không dùng số đo debug lịch sử làm số đo release.

## Kiểm tra mã nguồn công khai

Đã xuất đúng các file trong Git index sang thư mục mới, không có local.properties, .signing hoặc dữ liệu kiểm thử máy riêng; đặt ANDROID_HOME rồi chạy assembleRelease/testReleaseUnitTest/lintRelease thành công,99/99tests. Bài chụp ảnh landscape được chạy riêng từ thư mục chưa có ảnh và đạt; test tự tạo thư mục nên không còn phụ thuộc thứ tự.
