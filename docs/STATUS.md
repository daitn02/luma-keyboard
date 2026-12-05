# Trạng thái — Luma0.4.1 source đã công khai

Ngày2026-12-05. Theo yêu cầu người dùng, đã tạo commit và push source lên https://github.com/daitn02/luma-keyboard (PUBLIC, nhánh main, tài khoản daitn02). Đã xác minh truy cập anonymous và toàn bộ209file/tree khớp Git index. Origin đã gắn vào checkout này. Đã được người dùng yêu cầu chia sẻ build qua Releases: https://github.com/daitn02/luma-keyboard/releases/tag/v0.4.1 (latest, không prerelease). Không publish cửa hàng.

## Bản build công khai
Release v0.4.1 có2asset: LumaKeyboard-0.4.1-release.apk (160347080bytes/~153MiB) và file .apk.sha256. Digest máy chủ khớp SHA256=79bbc18c661a95248be3a2559a4f979fbe5630cc2d295bfab70bdef81b63cfe6, đã kiểm tra anonymous download HTTP200. Tag trỏ source a4230312277c6b86d27f53a105021c009becc05e, bản APK có runtime tương ứng; các commit sau chỉ cập nhật tài liệu. Không upload sourceZIP cục bộ hoặc logs/keys; Source ZIP/TAR do GitHub tạo từ tag. README có link tải, release notes có hướng dẫn cài/ABI/giới hạn.

## Source công khai và kiểm chứng
- Giữ đủ Kotlin/C++, resources, assets/corpus/model Việt/AAR Sherpa, tests, Gradle và notices. Khoảng102MiB nguồn, modelZIP56MiB dưới giới hạn GitHub100MiB; không dùng LFS.
- Loại .signing, password/DPAPI, .env, local.properties, attachments, build/cache/pycache, work/outputs và docs/qa/references/requirements/handoff riêng. Các file này vẫn giữ trên PC, không bị xóa. Secret/private-serial scan phần đã chọn không có kết quả; model/AAR Git blob khớp binary gốc.
- Các script OPPO vốn hardcode serial đã đổi sang --serial; không công khai serial thật. README/THIRD_PARTY_NOTICES/VALIDATION nêu build, privacy, giấy phép và giới hạn. Chưa chọn giấy phép mã nguồn mở chung cho mã riêng; không tự gán MIT, vẫn giữ license của từng thành phần.
- .gitattributes giữ LF/executable cho gradlew, binary assets không đổi. Xuất Git index sang thư mục sạch không .signing/local.properties, dùng ANDROID_HOME rồi assembleRelease/testReleaseUnitTest/lintRelease đạt99/99,0lỗi13cảnh báo.
- Phát hiện test screenshot landscape phụ thuộc thư mục tạo từ bài khác; đã thêm mkdir và recycle, kiểm tra độc lập từ thư mục mới đạt rồi full99đạt. Không đổi runtime app trong lượt công khai.

## Bản đang dùng trên OPPO
Luma0.4.1/code9 release, dev.luma.keyboard, mặc định Luma/Telex; nightauto/rotationfree/stay_on0 đã khôi phục. Không debugger/JNI debug, không debug fixture/replay/profiler/Compose tooling. Chưa minify để giữ JNI/engine.
Bản release đã cài-r không uninstall, firstInstallTime giữ nguyên, APK máy khớp gói giao.99release unit +10native gõ/UI +3voice kiểm tra/quan sát đạt; không thu câu nói mới. Fix Gõ thử bring-into-view theo caret/IME/landscape và version theo BuildConfig. Không dùng số perf debug làm benchmark release.
Outputs hiện có LumaKeyboard-0.4.1-release.apk, source.zip, báo cáo RELEASE/SHA256SUMS/HUONG-DAN. Gói source.zip là snapshot trước lượt công khai; GitHub có cập nhật docs/script/test mới nhất.

## Ký cập nhật — giữ nguyên khóa
Chứng thư công khai docs/release-signing-certificate.json, SHA256=5a190eaa03bf8369d22449b47c01879d23764bf445da338a8148e0d6c403f9e8. Private key .signing/luma-personal-release.p12 và password.dpapi ACL current Windows user/SYSTEM, không nằm GitHub/APK/sourcezip. KHÔNG tạo lại khóa; DPAPI cần tài khoản Windows hiện tại để xuất password khi chuyển PC.
Debug→release migration đã hoàn tất (installed-data + signature-permission continuity, không rollback/sharedUid/auth). Các bản sau dùng cùng khóa release; scripts/sign-personal-release.ps1 mặc định chỉ ký primary. Không debug key/uninstall/UTP. Chỉ lần chuyển mới dùng -CreateMigration trên API28+.
Build: gradlew.bat :app:assembleRelease :app:testReleaseUnitTest :app:lintRelease; ký bằng script trên; package-personal-release.py --serial <serial> cần báo cáo máy cục bộ bị ignore. SDK C:/DevTools/android-sdk, JDK17, NDK27/CMake3.22.1. Lấy serial bằng adb devices.

## Giữ nguyên và còn mở
Dynamic hitbox biên/tâm độc lập gợi ý, sửa dấu đã chốt, RenderNode cache, camera fullwidth điện thoại API30+,10nhóm emoji/cuộn/recents/tìmViệt-Anh đã triển khai. Voice Việt VietASR/Sherpa+Silero và12Vosk packs giữ nguyên, user đã hài lòng; không tự mở mic/upload/ghi nhật ký gõ.
Chưa full Gboard/iPhone hoặc chứng nhận không lỗi. ROADMAP còn sticker/GIF/menu công cụ, Kana→Kanji/corpus, skin-tone picker, globe menu/một tay, smart punctuation/math, gõ tay/multi-app/đa hãng/TalkBack/pin. Báo cáo máy riêng vẫn trong docs/qa cục bộ. Tiến độ lưu trong file; có thể mở chat mới cho lượt chỉnh tiếp.
