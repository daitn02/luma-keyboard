# Luma 0.6.3/code18 — tìm emoji tối ưu; đã cài Redmi
Ngày 2026-12-06. Chưa commit/push. APK outputs/LumaKeyboard-0.6.3-release.apk SHA 4A0C20E921739556DC234D9331FA65EE8A0A630E987B5B1098DA9F8A8D9F515C, khóa release, install -r Redmi (giữ dữ liệu). 0.6.2 (bảng nhớ tạm mới, rà Cài đặt, dấu câu thông minh) đã commit local dd9e583.

## Mới trong 0.6.3: tìm emoji
- Dữ liệu: emoji.tsv thêm tên + từ khóa CLDR 45 Anh/Việt và ~60 nhóm từ chat Việt/Anh có thứ hạng (scripts/prepare_emoji.py; nguồn CLDR ở work/cldr, ghi trong THIRD_PARTY_NOTICES). Asset 160→365 KB.
- EmojiRepository: chỉ mục từ đã bỏ dấu (khớp đúng > tiền tố > trong từ, mọi từ phải khớp), cụm từ, ưu tiên đúng dấu khi gõ có dấu, cộng điểm emoji gần đây và phổ biến; biến thể màu da chỉ hiện khi hỏi ("dark", "màu da").
- IosKeyboardView: ô tìm hiện chữ đã ghép Telex/VNI ("khocs"→"khóc"; từ không phải âm tiết Việt giữ phím gốc, "fire"), tìm cả phím thô; giữ truy vấn sau khi chọn để chèn liên tiếp; "Không có emoji phù hợp".
- Trước/sau (top 8, JVM): "tim" ⏲️ đầu → ❤️; "tym", "haha", "buồn", "cam on", "ca phe", "like" trống → đúng; "cuoi" ☺️ → 😂; "ngu" 👅 → 😴; "love" 🧤 → ❤️; "khocs" (qua bàn phím) trống → 😭. Tốc độ ~0.19 ms → 0.10–0.22 ms/phím (nhiễu đo), dựng chỉ mục 50–115 ms một lần trên luồng IO. Bảng đầy đủ: EmojiSearchBenchmarkTest → app/build/emoji-search-benchmark.txt.
- 165/165 unit (EmojiSearchTest 7 + KeyboardViewTest Telex), assembleRelease, lintRelease 0 lỗi (21 cảnh báo như cũ).
- Redmi native: khocs→khóc (😭 sau 🥲 vì 🥲 trong gần đây), tym→❤️, cam on→🙏, chèn 🙏🙏 giữ truy vấn, qzqx→báo không có. Ảnh outputs/emoji-search-0.6.3-*.png. Chưa thử VNI/sáng/ngang trên máy, chưa đo thời gian trên máy.

## Tiếp theo
1. Theme iOS 26: chụp native hàng emoji gần đây, clipboard/giọng nói/viết tay trên nền kính; OPPO nền đặc.
2. Chất lượng gợi ý/sửa từ như Laban; cân nhắc mở restoreForeign cho mọi ô.
3. Chưa native: trackpad trên app nhắn tin/web, smart touch, glide/undo với direct typing, OPPO (chưa cài 0.6.x).

## Lưu ý
- Redmi 7e34b69b. Helper work/qa-060.py (open/shot/nodes; `type` hỏng do dò Return xanh — dùng adb shell input tap theo tọa độ). work/qa-061-browser.py <package> <chuỗi...>. Build `.\gradlew.bat :app:testReleaseUnitTest :app:assembleRelease :app:lintRelease`, ký scripts/sign-personal-release.ps1. Khóa .signing không đưa Git.
- Repo public daitn02/luma-keyboard; Release mới nhất v0.6.4 (APK+sha256, 2026-12-06); v0.6.4, v0.6.3 và v0.4.1 đã gỡ file APK.

0.6.4/code19: trackpad phím cách kéo dọc lên/xuống dòng (ô nhiều dòng). 166/166 unit, lint 0 lỗi, SHA 4c21f643a03e3a49b2bb7d38111b95734271e7789ff90e393fd50ff3e7e9dd31, cài Redmi, native đạt. CHƯA commit/push; Release GitHub vẫn v0.6.3.
- 0.6.4 thêm: hàng quả cầu dưới 66→50dp (IME Redmi 1133→1079px, phím giữ nguyên); phím "," và "." bật mặc định (migration layoutVersion 2 bật một lần cho máy cũ, sau đó tôn trọng lựa chọn). 167/167 unit, lint 0 lỗi, SHA 45316d9a91e90b0a806a03825a4758e69814ea205a0e2e01f147f20afd10a9d3, đã cài Redmi. Trên Redmi user đang để Kiểu iOS 26 TẮT và chiều cao dọc 103% (không tự đổi). CHƯA commit/push.
- 0.6.4 cập nhật: chỉ phím "." (bỏ ","; layoutVersion 3 chuyển một lần). Tùy chọn mới "Nền kính mờ (Liquid Glass)" mặc định BẬT, độc lập với "Kiểu iOS 26" (bo góc/phím); trên Redmi đã bật lại Kiểu iOS 26 + kính. Redmi đang để Gboard làm bàn phím mặc định nên chưa chụp được bàn phím Luma. 167 unit, lint 0 lỗi, SHA d72a6b6116f8c52fc5b8ead4919ccc2153365c60d30cc8f253906cbc91a39850. đã commit.
- OPPO (PLG110, 3B167900J7500000): cài -r 0.6.1→0.6.4/code19, SHA APK trên máy khớp, firstInstallTime giữ nguyên, Luma là bàn phím mặc định. Chưa thử tay trên OPPO.
- Đã push main 49802af và tạo GitHub Release v0.6.4 (Latest, APK SHA d72a6b61…9850 khớp).

0.6.5/code20 (chưa commit): bỏ luôn phím "." (layoutVersion 4); bảng dịch ghi bản dịch thẳng vào ô app không gạch chân (replaceTranslation thay đúng đoạn đã ghi, app đổi chữ → hostCommitted; ô từ chối → quay về composing), ô nguồn bảng dịch cũng gõ không gạch chân. Native OPPO: gõ tiếp cập nhật tại chỗ, Xong + câu sau tự cách, xóa hết nguồn xóa bản dịch, đóng ‹ rồi gõ tiếp đúng. 167 unit, lint 0 lỗi, SHA 48ed4d259d3a036ab51a67e2d4d81ee47df50b1975bae0aede50379e73a3cb97, cài OPPO. Redmi chưa cài 0.6.5 (không kết nối). Lưu ý: 1 ảnh chụp thấy vùng phím trống thoáng qua khi gõ trong bảng dịch (chụp lại thì bình thường) — theo dõi xem có nháy thật không. Helper qa-050 nhận LUMA_SERIAL và LUMA_SPACE_Y (OPPO: 2000, bảng dịch 2022; nút ‹ bảng dịch y≈1232).
- Ẩn thanh nút hệ thống dưới bàn phím (⌄ ẩn bàn phím/đổi bàn phím) mà ColorOS vẽ khi điều hướng cử chỉ: Android 16+ gọi insetsController.hide(captionBar()) ở onStartInputView. Native OPPO (Android 16/API 36): nút ⌄ biến mất, bàn phím thấp hơn. Android <16 bỏ qua. OPPO đang bật "Hàng số" (lựa chọn user). Đã commit + GitHub Release v0.6.5.

0.6.6/code21 (đã commit + Release v0.6.6): Dịch/Clipboard/Viết tay/Mic chuyển xuống hàng dưới cùng cạnh quả cầu (kiểu iPhone: quả cầu trái, mic phải), bỏ hàng nút trên và nút lưới ⊞; thanh gợi ý chỉ còn gợi ý. Native OPPO: hàng dưới 🌐 · 文A · 📋 (mic không hiện vì OPPO đang tắt Nhập bằng giọng nói). 167 unit, lint 0 lỗi, SHA fc1ca42e0e68bf31d24439fc4c2bd4918a27f1e70228f830241c2f64fc53608c. Đã xóa APK v0.6.4 trên Releases (Latest v0.6.5). outputs/LumaKeyboard-0.6.5-release.apk đã tải lại từ GitHub sau khi bị ký đè do build lỗi.

0.6.7/code22 (đã commit + Release v0.6.7): sửa trackpad kéo mạnh làm mất con trỏ — kéo dọc không dùng phím mũi tên nữa (mũi tên ở dòng đầu/cuối làm Android chuyển focus ra ngoài ô), tính dòng trên snapshot theo xuống dòng cứng, giữ cột, dừng ở đầu/cuối; fallback mũi tên ngang dừng ở mép văn bản. 168 unit, lint 0 lỗi, SHA 2d17cd2f413d98b397f33002d4039a3a0a2fb85beb29a04e35904f25572c812b, đã cài OPPO nhưng CHƯA thử tay (máy đang khóa màn hình). Release GitHub v0.6.6 (Latest), v0.6.5 còn APK.
- 0.6.7 thêm (góp ý FB): Telex "ua"+w cuối từ → ưa (chuaw→chưa, luawr→lửa, vuawf→vừa; quaw→quă giữ nguyên), VNI chua7→chưa; hàng emoji gần đây trên thanh gợi ý thành tùy chọn "Emoji gần đây khi chưa có gợi ý" (Chỉnh sửa và đề xuất), mặc định TẮT. 169 unit, lint 0 lỗi, SHA 6223c7df6c7b63576a5730af8eecd2a717433fc003c329ec49fe68e9997a7b42, đã cài OPPO; native: Telex "Chưa lửa vừa" đúng, trackpad kéo mạnh không mất con trỏ. Đã commit.
- 0.6.7 thêm: bàn phím số/ký hiệu tự về chữ sau khi gõ ký tự rồi bấm phím cách (kiểu iPhone; phím cách khi chưa gõ gì thì ở lại). Native OPPO: "?" + cách → bàn phím chữ, Shift tự bật. 170 unit, lint 0 lỗi, SHA 8248b66a1448c8b87ed54b421f09bf680d543252cc01327ab74d36d833f82868. Đã commit.
- GitHub: Release Latest v0.6.7 (APK+sha256); đã gỡ APK của v0.6.6 và v0.6.5 (cùng v0.6.4, v0.6.3, v0.4.1 trước đó).
