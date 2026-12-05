# Trạng thái — chuẩn bị công khai mã nguồn Luma0.4.1

Ngày2026-12-05. Người dùng yêu cầu bản release dùng hằng ngày, không debug. Đã ký/cài đè trên OPPO Find X9 Pro PLG110 / Dimensity9500 / Android16, serial lấy từ adb devices; giữ firstInstallTime, không uninstall/UTP, không publish cửa hàng/agent/tự mở micro; yêu cầu GitHub mới cho phép commit/push source.

## Công việc hiện hành
Người dùng yêu cầu full source lên GitHub công khai; được phép tạo commit/repo/push cho yêu cầu này. Tài khoản daitn02, repo dự kiến luma-keyboard. Đã rà soát209file, loại secrets/serial/attachments/log máy riêng; cây Git sạch assembleRelease/testReleaseUnitTest/lintRelease đạt99/99 và0lỗi13cảnh báo. Chuẩn bị tạo repo/push, không upload APK/khóa. Một mục ROADMAP đang làm.

## Bản hiện tại
- versionName0.4.1/code9, applicationId dev.luma.keyboard. APK outputs/LumaKeyboard-0.4.1-release.apk ký RSA3072 bằng chứng thư riêng SHA256=5a190eaa03bf8369d22449b47c01879d23764bf445da338a8148e0d6c403f9e8. Không debuggable/JNI debug, không debug fixtures/replay/profiler/Compose debug tooling. Không minify để giữ JNI/engine.
- Khóa .signing/luma-personal-release.p12 và password.dpapi được ACL chỉ tài khoản Windows hiện tại/SYSTEM; DPAPI gắn tài khoản. Không nằm trong source zip/Git/APK. KHÔNG tạo lại khóa. Metadata công khai docs/release-signing-certificate.json, quy trình docs/release-signing.md.
- Chuyển debug→release đã xong bằng proof-of-rotation API28+ rồi cài APK chính chỉ ký cert release. Lượt đầu duplicate signature permission AndroidX; đã bật permission continuity, giữ installed-data, không rollback/sharedUid/auth. Cập nhật sau dùng cùng khóa release và install-r, không debug key/uninstall. Script mặc định không tạo migration; chỉ lần đầu dùng -CreateMigration.
- Sửa kèm SettingsActivity: BringIntoViewRequester theo caret/focus/IME/layout/text trong Gõ thử để không bị che landscape, bound offset theo layout hiện tại; phiên bản/footer lấy BuildConfig đúng release thay nhãn0.3kiểm thử. Không đổi voice engine/model.

## Kiểm chứng
-99/99 testReleaseUnitTest đạt; assembleRelease và lintRelease đạt,0lỗi13cảnh báo. apksigner v2/v3 verify và zipalign16KiB đạt. Android run-as từ chối vì non-debuggable; APK trên máy khớp SHA256 gói giao.
- OPPO release10/10 gõ/UI thực trong sản phẩm: Telex, sửa dấu viềSpaceDelete+s→viế, globeEnglish, nhóm động vật emoji/xóa grapheme/ABC/Return, Enter sáng-tối, ngang fullwidth và gõ. Lượt đầu9/10 trước sửa field hidden giữ trong qa. Không dùng EditorFixtureActivity.
- Voice release3/3 kiểm tra/quan sát: ảnh model Việt ngoại tuyến và Bắt đầu nghe sẵn sàng, AppOps micro không chạy, ABC gõ lại đúng. Harness đầu0/1 do chờ heading bị ẩn ởlandscape; giữ báo cáo và quan sát ảnh giải thích. Không thu câu nói mới; user đã ưng voice0.3,15file engine/model/thư viện giữ nguyên trước lượt release.
- Mã gõ0.4 giữ nguyên: dynamic hitbox biên/tâm và công tắc độc lập gợi ý, mở lại từ Việt sau xóa/cursor, RenderNode cache, fullwidth camera API30+ điện thoại,10nhóm emoji44dp/cuộn ngang/recents/tìmViệt-Anh.0.4có99debug tests và90checks/quan sát native theo pha, docs/qa/STATUS-0.4.0.md; không gộp vào13checks release.
- Perf0.4debug lịch sử3×120chạm/80ms: baseline22.98%deadline trễ; final16.38% (lượt khác9.80%), drawp95median3.98→1.34ms, keyp95~11.4→11.5ms; văn bản đúng, cache record1/run. Chưa benchmark lại release; không kết luận mượt iPhone.
- Mô phỏng smart touch closed-loop15.360touch: Anh669→420lỗi (hại14), Việt507→368(hại39), không humanaccuracy. Chi tiết/nguồn docs/systems/smart-touch.md.

## Gói giao và máy
Outputs0.4.1: APK release, source.zip không khóa, KIEM-THU-RELEASE.txt, SHA256SUMS và HUONG-DAN.txt. scripts/package-personal-release.py kiểm tra chữ ký, flags/DEX,release tests/lint, native reports, APK trên máy và archive trước giao. APK debug0.4.0 là gói lịch sử.
Để Luma làm IME mặc định/Telex theo yêu cầu dùng hằng ngày; đã khôi phục nightauto/rotationfree/stay_on0, đóng Gõ thử/mic về SettingsActivity. Dữ liệu gõ thử chỉ ở màn thử, không lưu. files/perf diagnostic cũ đã dọn ở0.4; không xóa model.
JDK17/SDK35/NDK27/CMake3.22.1; adb C:/DevTools/android-sdk/platform-tools/adb.exe. Build-release/test/lint rồi scripts/sign-personal-release.ps1; package-personal-release.py --serial <serial>. Không chạy scripts/package_outputs.py cho release (chỉ gói debug lịch sử).

## Còn mở
Bản release có toàn bộ chức năng đã triển khai, không hạn dùng/khóa tính năng; chưa full Gboard/iPhone hoặc chứng nhận không lỗi. ROADMAP: sticker/GIF/menu công cụ, Kana→Kanji/corpus, skin-tone picker, globe menu/một tay, smart punctuation/math; gõ tay/multi-app/đa hãng/TalkBack/pin. Voice giữ nguyên; không tự bật mic hoặc upload nội dung. Tiến độ lưu trong file; có thể mở chat mới cho lượt chỉnh tiếp.
