Source: https://android.googlesource.com/platform/packages/inputmethods/PinyinIME
Commit: 49aebad1c1cfbbcaa9288ffed5161e79e57c3679
Apache-2.0. Runtime sources only. Local changes: remove private cutils logging header; read wire uint32 through temporary for LP64; release lemma-index allocation. Native wrapper is Luma code. Binary dictionary is the unmodified AOSP asset. No user dictionary or learning enabled.
