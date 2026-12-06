# Thành phần bên thứ ba

Mỗi tài sản/dependency có giấy phép riêng. Giữ bản license/NOTICE trong `docs/licenses/`, `app/src/main/assets/licenses/`, headers và attribution gốc trong mã native. Không áp dụng giấy phép mới thay các giấy phép này.

| Thành phần | Nguồn | Giấy phép/ghi chú |
|---|---|---|
| AOSP PinyinIME và từ điển | https://android.googlesource.com/platform/packages/inputmethods/PinyinIME | Apache2.0; AOSP-PINYIN-NOTICE và headers native |
| wordfreq, Robyn Speer | https://github.com/rspeer/wordfreq | Mã công cụ Apache2.0; dữ liệu dẫn xuất CC-BY-SA4.0. WORDFREQ-NOTICE giữ attribution/nguồn; corpus assets/glide được trích/rút gọn cho Luma |
| Unicode emoji data | https://unicode.org/Public/emoji/15.1/emoji-test.txt | Unicode license; emoji hiển thị bằng font Android |
| Unicode CLDR 45 emoji annotations (en, vi) | https://github.com/unicode-org/cldr/tree/release-45/common/annotations | Unicode License v3; từ khóa tìm emoji trong assets/emoji.tsv |
| Inter | https://github.com/google/fonts/tree/main/ofl/inter | SIL-OFL1.1 |
| VietASR model | https://huggingface.co/zzasdf/viet_iter3_pseudo_label | Apache2.0 theo nguồn; VOICE-NOTICE |
| Zipformer int8 conversion | https://huggingface.co/csukuangfj/sherpa-onnx-zipformer-vi-int8-2025-04-20 | Không đổi trọng số/tên model; repackZIP cùng Silero cho Android |
| Sherpa-ONNX2.0.3 | https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.3 | Apache2.0; AAR vendored và dependency notices |
| ONNXRuntime1.28.2 | https://github.com/csukuangfj/onnxruntime-libs/releases/tag/v1.28.2 | MIT và third-party notices |
| Silero VAD | https://github.com/snakers4/silero-vad | MIT |
| Vosk Android0.3.75 | https://github.com/alphacep/vosk-api | Apache2.0; Maven |
| JNA5.18.1 | https://github.com/java-native-access/jna | Lựa chọn Apache2.0 của dual license |
| AndroidX/Compose/DataStore | https://developer.android.com/jetpack/androidx | Dependency Maven; giấy phép upstream |
| ML Kit Digital Ink19.0.0 | https://developers.google.com/ml-kit/vision/digital-ink-recognition/android | SDK theo điều khoản Google; không phải toàn bộ ML Kit có mã nguồn trong repository này |

Nguồn, SHA256 model/AAR và model Vosk tùy chọn trong VOICE-NOTICE. Scripts prepare_glide_data.py/prepare_emoji.py/vendor_pinyin.py ghi quy trình chuẩn bị.

Không có font SF, đồ họa emoji hoặc mã nguồn/tài sản độc quyền Apple. Các giấy phép bên thứ ba không tự cấp giấy phép cho mã ứng dụng do Luma viết.
