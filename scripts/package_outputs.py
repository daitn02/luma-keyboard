"""Package verified current outputs; no SDK paths, keys, caches or scratch data."""
from pathlib import Path
import shutil,hashlib,zipfile,json,re,xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
out=root/'outputs';out.mkdir(exist_ok=True)
meta=json.loads((root/'app/build/outputs/apk/debug/output-metadata.json').read_text())
version=meta['elements'][0]['versionName']
tests=[ET.parse(p).getroot() for p in (root/'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
total=sum(int(t.attrib['tests']) for t in tests)
assert total>=68 and all(int(t.attrib['failures'])+int(t.attrib['errors'])==0 for t in tests),'Local tests missing/failing'
lint=(root/'app/build/reports/lint-results-debug.txt').read_text(encoding='utf-8')
assert re.search(r'\b0 errors, \d+ warnings',lint),'Lint has errors or missing result'

# Current OPPO release: reports must belong to this validation run, never reuse Redmi baseline counts.
if version in ('0.3.0','0.4.0'):
    groups=(['oppo-device-results.json','oppo-emoji-results.json','oppo-voice-ui-results.json','oppo-glyph-results.json','oppo-product-glyph-results.json'] if version=='0.3.0'else ['oppo-v04-device-results.json','oppo-v04-emoji-categories-results.json','oppo-v04-emoji-search-results.json','oppo-v04-glyph-results.json','oppo-v04-camera-results.json','oppo-smart-touch-results.json','oppo-vietnamese-reedit-results.json'])
    checks=[]
    for name in groups:
        values=json.loads((root/'docs/qa'/name).read_text(encoding='utf-8'))
        assert values and all(v['passed'] for v in values),name+' missing/failing'
        checks.extend(values)
    assert total>=(76 if version=='0.3.0'else 99)
    if version=='0.4.0':
        profile=json.loads((root/'docs/qa/oppo-perf-final.json').read_text(encoding='utf-8'))
        assert profile['version']==version and len(profile['runs'])==3
        assert all(r['textCorrect']and r['keys']==120 and r['bodyCacheRecords']<=2 for r in profile['runs'])
        preserved=json.loads((root/'docs/qa/voice-preserved-0.4.0.json').read_text(encoding='utf-8'))
        assert preserved and all(v['unchanged']for v in preserved)
    apk=out/f'LumaKeyboard-{version}-debug.apk'
    shutil.copy2(root/'app/build/outputs/apk/debug/app-debug.apk',apk)
    guide=out/'HUONG-DAN.txt';shutil.copy2(root/'docs/GUIDE.txt',guide)
    qa=out/f'Luma-{version}-KIEM-THU-OPPO.txt'
    shutil.copy2(root/f'docs/qa/STATUS-{version}.md',qa)
    paths=[root/name for name in ['.gitignore','AGENTS.md','README.md','build.gradle.kts','settings.gradle.kts','gradle.properties','gradlew','gradlew.bat']]
    for name in ['app','gradle','docs','scripts']:
        paths.extend(p for p in (root/name).rglob('*') if p.is_file() and not {'build','.cxx','__pycache__'} & set(p.relative_to(root).parts))
    archive=out/f'LumaKeyboard-{version}-source.zip'
    with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
        for path in sorted(set(paths)):z.write(path,'LumaKeyboard/'+path.relative_to(root).as_posix())
    files=[apk,archive,guide,qa]+sorted(out.glob('Luma-oppo-v04-*.png'if version=='0.4.0'else'Luma-oppo-*.png'))
    sums=out/f'Luma-{version}-SHA256SUMS.txt'
    sums.write_text('\n'.join(f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}' for p in files)+'\n',encoding='utf-8')
    print(f'{total} local tests; {len(checks)} OPPO checks/observations; '+re.search(r'\b0 errors, \d+ warnings',lint).group())
    for p in [apk,archive,qa,sums]:print(f'{p.name}: {p.stat().st_size:,} bytes')
    raise SystemExit(0)

groups=['smoke','extra','expanded','preferences','correction','clipboard','spell','media-voice']
checks=[]
qa=root/'docs/qa';qa.mkdir(exist_ok=True)
for group in groups:
    path=root/f'work/redmi-{group}-results.json'
    values=json.loads(path.read_text(encoding='utf-8'))
    assert values and all(v['passed'] for v in values),f'{group} missing/failing'
    checks.extend(values)
    shutil.copy2(path,qa/path.name)
apk=out/f'LumaKeyboard-{version}-debug.apk'
shutil.copy2(root/'app/build/outputs/apk/debug/app-debug.apk',apk)
report=['KIỂM THỬ LUMA '+version+' — 2026-12-05','Redmi Turbo4Pro · Android16/API36 · HyperOS3',
        f'{total} JVM/Robolectric tests đạt; '+re.search(r'\b0 errors, \d+ warnings',lint).group(),
        f'{len(checks)} kiểm tra vật lý/quan sát trong fixture Luma; không phải instrumentation JUnit.','']
report.extend('PASS — '+v['check'] for v in checks)
report.extend(['','Voice native: nạp model Việt và decode PCM im lặng đạt. Máy thiếu TTS Việt offline; đây KHÔNG phải test câu nói/micro hay độ chính xác nhận dạng.',
    'Quyền micro đã cấp; hệ thống ghi nhận một phiên micro khoảng1,9giây đã kết thúc. Chưa có xác nhận nhận đúng câu nói; không tự bật mic để kiểm thử.',
    'PNG đã qua InputConnection receiver hỗ trợ image/png. Chưa nghiệm thu mọi app nhận ảnh hoặc auto-capture screenshot/quyền ảnh trên máy.',
    'Viết tay Hanzi zh-Hans/vẽ-chọn 十 đã đạt ở baseline0.1.0; chưa chạy lại nhận nét trong lượt0.2.0. Chỉ có nút viết tay ở tiếng Trung.',
    'Các bài theme/ngang/candidate Pinyin/Kana/Nga/glide được chạy lại cho0.2.0. Telex mặc định và SYSTEM theo máy.',
    'Gợi ý/sửa lỗi là prefix/edit-distance trên lexicon thật; grammar chỉ quy tắc cơ bản Việt/Anh, không prediction câu như Gboard.',
    'ML Kit có metrics SDK và tải/cập nhật model. Voice Vosk trên máy, mô hình khác tải theo thao tác riêng; không upload audio/text.',
    '19phương thức, Nhật chưa Kanji, voice13packs; chưa toàn bộ ngôn ngữ/chất lượng Gboard.',
    'Baseline cũ26.56%jank/p95=20ms trước đổiUI/engine không đại diện bản mới. Chưa chứng minh mượt iPhone; ma trận app/WebView/TalkBack/font lớn/pin/đa hãng còn mở.'])
(out/'KIEM-THU-REDMI.txt').write_text('\n'.join(report)+'\n',encoding='utf-8-sig')
shutil.copy2(root/'docs/GUIDE.txt',out/'HUONG-DAN.txt')
images=['redmi-v02-settings.png','redmi-v02-options.png','redmi-v02-keyboard-light.png','redmi-v02-keyboard-dark.png','redmi-landscape-light.png','redmi-landscape-dark.png','redmi-v02-voice.png','redmi-v02-image.png']
files=[apk,out/'HUONG-DAN.txt',out/'KIEM-THU-REDMI.txt']
for name in images:
    path=root/'work'/name
    assert path.is_file(),name+' screenshot missing'
    target=out/('Luma-'+name)
    shutil.copy2(path,target);files.append(target)
paths=[root/name for name in ['.gitignore','AGENTS.md','README.md','build.gradle.kts','settings.gradle.kts','gradle.properties','gradlew','gradlew.bat']]
for name in ['app','gradle','docs','scripts']:
    paths.extend(p for p in (root/name).rglob('*') if p.is_file() and not {'build','.cxx','__pycache__'} & set(p.relative_to(root).parts))
archive=out/f'LumaKeyboard-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED) as z:
    for path in sorted(set(paths)):z.write(path,'LumaKeyboard/'+path.relative_to(root).as_posix())
files.append(archive)
(out/'SHA256SUMS.txt').write_text('\n'.join(f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}' for p in files)+'\n',encoding='utf-8')
for p in files:print(f'{p.name}: {p.stat().st_size:,} bytes')
