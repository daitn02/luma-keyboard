"""Vendor the Apache-2.0 AOSP runtime decoder, preserving source notices and documenting local patches."""
from pathlib import Path
import re,shutil
root=Path(__file__).resolve().parents[1]
source=root/'work/vendor/PinyinIME'
dest=root/'app/src/main/cpp/aosp'
core='dictlist dicttrie lpicache matrixsearch mystdlib ngram pinyinime searchutility spellingtrie splparser userdict utf16char'.split()
for sub in ['include','share']:(dest/sub).mkdir(parents=True,exist_ok=True)
for p in (source/'jni/include').glob('*.h'):shutil.copy2(p,dest/'include'/p.name)
for name in core:
    s=(source/f'jni/share/{name}.cpp').read_text(encoding='utf-8')
    s=s.replace('#include <cutils/log.h>','// Luma: private Android logging header removed; performance logging is disabled.')
    # Old dictionaries serialize scalars as uint32 even when in-memory fields are size_t.
    pattern=r'fread\(\s*&([A-Za-z_][A-Za-z0-9_]*)\s*,\s*sizeof\(uint32\)\s*,\s*1\s*,\s*([A-Za-z_][A-Za-z0-9_]*)\s*\)'
    s=re.sub(pattern,lambda m:f'([&]() {{ uint32 wire=0; size_t read=fread(&wire,sizeof(wire),1,{m[2]}); {m[1]}=wire; return read; }}())',s)
    if name=='dicttrie':
        marker='void DictTrie::free_resource() {'
        s=s.replace(marker,marker+'\n  // Luma: release the lemma-index allocation omitted by upstream.\n  free(lma_idx_buf_); lma_idx_buf_ = NULL;')
    (dest/f'share/{name}.cpp').write_text(s,encoding='utf-8')
shutil.copy2(source/'NOTICE',dest/'NOTICE')
asset=root/'app/src/main/assets/pinyin';asset.mkdir(parents=True,exist_ok=True)
shutil.copy2(source/'res/raw/dict_pinyin.dat',asset/'dict_pinyin.dat')
shutil.copy2(source/'NOTICE',root/'docs/licenses/AOSP-PINYIN-NOTICE.txt')
shutil.copy2(source/'NOTICE',root/'app/src/main/assets/licenses/AOSP-PINYIN-NOTICE.txt')
(dest/'README.md').write_text('Source: https://android.googlesource.com/platform/packages/inputmethods/PinyinIME\nCommit: 49aebad1c1cfbbcaa9288ffed5161e79e57c3679\nApache-2.0. Runtime sources only. Local changes: remove private cutils logging header; read wire uint32 through temporary for LP64; release lemma-index allocation. Native wrapper is Luma code. Binary dictionary is the unmodified AOSP asset. No user dictionary or learning enabled.\n',encoding='utf-8')
print('Vendored AOSP decoder and system dictionary')
