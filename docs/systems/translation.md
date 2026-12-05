# Dịch trong IME —0.5

Google ML Kit on-device Translation17.0.3; danh sách ngôn ngữ từ TranslateLanguage, >=50. Model tải explicit qua Wi-Fi/current; ~30MB/ngôn ngữ, tiếng Anh pivot theo SDK. Không cloud fallback hoặc gửi text để dịch. SDK có modelupdates và metrics theo terms, công bố ở UI/privacy/README. Official attribution PNG giữ nguyên từ zip Google, chỉ dùng theo branding. Chưa full chất lượng Gboard/Cloud.

KeyboardTranslator giữ EditableInputConnection và InputSession riêng; mọi phím/emoji/cursor/glide/CJK đi vào nguồn nội bộ, chỉ Insert/Return với kết quả đúng token+field mới chèn host. Callback model/translate có cancellation/version/field guards; editor generation mới đóng/wipe draft. Không lưu lịch sử hoặc học từ bảng dịch. Model tải SDK không cung cấp cancel thực; Hủy chờ bỏ kết quả và nói rõ task có thể tiếp tục. Timeout/error có trạng thái thử lại; client close khi rời panel. Pinyin dùng cùng worker/decoder với IME, không mở nativeglobal decoder ở hai thread.

Nguồn và kết quả tối đa1000 ký tự đầu vào, auto debounce450ms; source/target selector/swap/ABC, bản dịch preview trước Insert. Source/target hiện mặc định theo keyboard khi mở, chưa nhớ cặp sau đóng; không giữ draft qua việc app tạo lại ô nhập khi xoay để tránh chèn nhầm field. Layout0.5.1 hai hàng toolbar40dp (ngang36dp)+source44dp, chỉthêmpreview28dp khi có kết quả/notice; Chèn/Tải/Hủy trên toolbar, sourceXclear, chạm previewmở đầyđủkèm badge. BỏstriptrốngLatin, footer42dpportrait; IME vẫn giữ navigation/caption và giới hạn chiều cao.

Tests: TranslationDraft stale text/pair/field/close; catalog/space labels; realEditText Telex nguồn riêng với fakeengine, chèn explicit/một lần/fieldguard. Native Redmi0.5: Tôi yêu em→I love you; đảo I love you→Tôi yêu bạn; host chỉ nhận sau Chèn, nguồnclear; tắt WiFi (mobilecũ0) hello→xin chào đạt và WiFi1đãrestore. Các case dịch/swap/offline ban đầu ở0.5.0 (backendkhôngđổi); final0.5.1 source khôngleak/chèn đúng và compactdọc-ngang/sáng-tối đã chạy máy.120unit/build/lint đạt0lỗi17cảnhbáo, kýreleasecũ, SHAAPKmáykhớp.

Nguồn API/terms/brand đã đọc2026-12-05:
- https://developers.google.com/ml-kit/language/translation/android
- https://developers.google.com/ml-kit/language/translation
- https://developers.google.com/ml-kit/language/translation/translation-language-support
- https://developers.google.com/ml-kit/terms
- https://developers.google.com/ml-kit/language/translation/translation-terms
- https://docs.cloud.google.com/translate/attribution
- https://docs.cloud.google.com/static/translate/images/google-translate-attribution.zip
