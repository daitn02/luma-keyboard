"""Verify and package a signed personal release; private signing material is never archived."""
from pathlib import Path
import argparse, hashlib, json, re, shutil, subprocess, xml.etree.ElementTree as ET, zipfile

ROOT=Path(__file__).resolve().parents[1]
parser=argparse.ArgumentParser()
parser.add_argument('--serial',required=True)
args=parser.parse_args()
QA=ROOT/'docs/qa';OUT=ROOT/'outputs'
SDK=Path('C:/DevTools/android-sdk')
BUILD=SDK/'build-tools/36.0.0'
ADB=[str(SDK/'platform-tools/adb.exe'),'-s',args.serial]
def run(command):
    return subprocess.run(list(map(str,command)),capture_output=True,check=True,encoding='utf-8',timeout=60).stdout
metadata=json.loads((ROOT/'app/build/outputs/apk/release/output-metadata.json').read_text(encoding='utf-8'))
version=metadata['elements'][0]['versionName']
apk=OUT/f'LumaKeyboard-{version}-release.apk'
signature=run([BUILD/'apksigner.bat','verify','--verbose','--print-certs',apk])
certificate=re.search(r'Signer #1 certificate SHA-256 digest: (\w+)',signature).group(1)
expected=json.loads((ROOT/'docs/release-signing-certificate.json').read_text(encoding='utf-8'))
assert certificate==expected['sha256'],'Unexpected signing certificate'
(QA/f'release-{version}-signature.txt').write_text(signature,encoding='utf-8')
run([BUILD/'zipalign.exe','-c','-P','16','4',apk])
badging=run([BUILD/'aapt2.exe','dump','badging',apk])
assert 'application-debuggable'not in badging
assert f"versionName='{version}'"in badging
with zipfile.ZipFile(apk)as z:
    dex=[z.read(n)for n in z.namelist()if re.fullmatch(r'classes\d*\.dex',n)]
    assert dex and all(b'Ldev/luma/keyboard/debug/'not in b for b in dex)
    assert all(b'Landroidx/compose/ui/tooling/ComposeViewAdapter;'not in b for b in dex)
tests=[ET.parse(p).getroot()for p in (ROOT/'app/build/test-results/testReleaseUnitTest').glob('TEST-*.xml')]
total=sum(int(t.attrib['tests'])for t in tests)
assert total>=99 and all(int(t.attrib['failures'])+int(t.attrib['errors'])==0 for t in tests)
lint=(ROOT/'app/build/reports/lint-results-release.txt').read_text(encoding='utf-8')
lint_summary=re.search(r'0 errors, \d+ warnings',lint)
assert lint_summary,'Release lint missing or failing'
groups=[f'oppo-release-{version}-results.json',f'oppo-release-{version}-voice.json']
checks=[]
for name in groups:
    values=json.loads((QA/name).read_text(encoding='utf-8'))
    assert values and all(v['passed']for v in values),name
    checks.extend(values)
sha=hashlib.sha256(apk.read_bytes()).hexdigest()
package=run(ADB+['shell','dumpsys','package','dev.luma.keyboard'])
assert f'versionName={version}'in package
flags=[line.strip()for line in package.splitlines()if 'flags=['in line or'pkgFlags=['in line]
assert all('DEBUGGABLE'not in line for line in flags)
probe=subprocess.run(ADB+['shell','run-as','dev.luma.keyboard','id'],capture_output=True,encoding='utf-8')
assert probe.returncode!=0 and'not debuggable'in(probe.stdout+probe.stderr)
base=run(ADB+['shell','pm','path','dev.luma.keyboard']).strip().removeprefix('package:')
assert run(ADB+['shell','sha256sum',base]).split()[0]==sha,'Installed APK differs from delivered APK'
before=json.loads((QA/'oppo-release-before-update.json').read_text(encoding='utf-8'))
old_first=re.search(r'firstInstallTime=(.+)','\n'.join(before['packageLines'])).group(1).strip()
assert re.search(r'firstInstallTime=(.+)',package).group(1).strip()==old_first,'App installation was replaced'
contract=dict(version=version,apkBytes=apk.stat().st_size,apkSha256=sha,certificateSha256=certificate,
    debuggable=False,debugActivitiesAbsent=True,composeDebugToolingAbsent=True,releaseUnitTests=total,
    lint=lint_summary.group(),zipAligned16k=True,installedApkMatches=True,firstInstallTimePreserved=True,runAsRejected=True,
    nativeChecks=len(checks))
(QA/f'release-{version}-contract.json').write_text(json.dumps(contract,indent=2),encoding='utf-8')
(QA/'oppo-release-install.json').write_text(json.dumps(dict(version=version,installedApkSha256=sha,
    sameAsDeliveredApk=True,firstInstallTimePreserved=True,debuggable=False,runAsRejected=True),indent=2),encoding='utf-8')
report=[f'LUMA {version} — RELEASE CÁ NHÂN','Ngày: 2026-12-05',
    f'Thiết bị kiểm thử ADB: {args.serial}.',
    'Đã ký bằng khóa release riêng, cài đè không gỡ app và giữ firstInstallTime.',
    'APK đang cài khớp SHA256 với APK giao. Tắt debuggable/JNI debug; run-as bị Android từ chối.',
    'Không chứa debug fixture, bộ replay/profiler hay Compose debug tooling.',
    f'{total} testReleaseUnitTest đạt; assembleRelease/lintRelease đạt; '+lint_summary.group()+'.',
    f'{len(checks)} kiểm tra native trên APK release hiện tại trong sản phẩm Gõ thử, không dùng debug fixture.','']
report+=['PASS — '+v['check']for v in checks]
report+=['','Sửa kèm: ô Gõ thử cuộn đến caret khi bàn phím mở/xoay ngang; tên phiên bản lấy từ build, không còn nhãn0.3 kiểm thử trên release.',
    'Lượt release smoke đầu9/10 phát hiện lỗi ô Gõ thử bị che ở landscape; giữ báo cáo before-editor-fix, sửa bring-into-view và chạy lại10/10 đạt. Voice harness đầu chờ heading Sẵn sàng bị ẩn trong landscape nên0/1; ảnh thực tế cho thấy model đã sẵn sàng. Voice hiện gồm quan sát ảnh nút Bắt đầu nghe/trạng thái ngoại tuyến, AppOps micro không chạy và chạm ABC gõ lại đúng; không coi là benchmark ASR.',
    'Giọng nói: chuẩn bị bộ nhận dạng offline đạt, nút Bắt đầu nghe sẵn sàng; không mở micro hoặc kiểm tra câu nói mới. Engine/model không thay đổi.',
    'Nâng cấp một lần qua proof-of-rotation trên API28+ rồi cài APK chính chỉ ký khóa release mới. Lượt migration đầu lỗi quyền receiver AndroidX; đã giữ quyền signature continuity và cập nhật thành công. Không uninstall/xóa dữ liệu.',
    'Khóa riêng và mật khẩu DPAPI ở .signing (quyền tài khoản Windows hiện tại/SYSTEM), không nằm trong APK hoặc source zip. Giữ thư mục này để ký các bản cập nhật; không tạo khóa mới thay thế.',
    'Đây là build release cá nhân có toàn bộ chức năng đã triển khai, không hạn dùng/khóa tính năng. Chưa chứng nhận không lỗi hoặc full Gboard/iPhone; sticker/GIF, Kana→Kanji và các mục ROADMAP còn mở. Chưa nghiệm thu mọi app/máy hoặc publish cửa hàng.',
    'Số đo hiệu năng0.4.0 là debug replay lịch sử, không dùng làm benchmark release0.4.1.',
    'Nguồn: https://developer.android.com/tools/apksigner ; https://developer.android.com/studio/publish/app-signing ; https://developer.android.com/reference/kotlin/androidx/compose/foundation/relocation/BringIntoViewRequester',
    '',f'SHA256 APK: {sha}',f'SHA256 certificate: {certificate}']
qa_file=OUT/f'Luma-{version}-KIEM-THU-RELEASE.txt'
qa_file.write_text('\n'.join(report)+'\n',encoding='utf-8-sig')
guide=OUT/'HUONG-DAN.txt';shutil.copy2(ROOT/'docs/GUIDE.txt',guide)
paths=[ROOT/name for name in ['.gitignore','AGENTS.md','README.md','build.gradle.kts','settings.gradle.kts','gradle.properties','gradlew','gradlew.bat']]
for directory in ['app','gradle','docs','scripts']:
    paths.extend(p for p in (ROOT/directory).rglob('*')if p.is_file()and not {'build','.cxx','__pycache__'}&set(p.relative_to(ROOT).parts))
archive=OUT/f'LumaKeyboard-{version}-source.zip'
with zipfile.ZipFile(archive,'w',zipfile.ZIP_DEFLATED)as z:
    for path in sorted(set(paths)):
        assert path.suffix.lower()not in {'.p12','.jks','.keystore','.dpapi'}
        z.write(path,'LumaKeyboard/'+path.relative_to(ROOT).as_posix())
files=[apk,archive,guide,qa_file]+sorted(OUT.glob('Luma-release-041-*.png'))
sums=OUT/f'Luma-{version}-SHA256SUMS.txt'
sums.write_text('\n'.join(f'{hashlib.sha256(p.read_bytes()).hexdigest()}  {p.name}'for p in files)+'\n',encoding='utf-8')
with zipfile.ZipFile(archive)as z:assert z.testzip()is None
print(json.dumps(contract,indent=2))
print(f'Packaged {apk.name}, {archive.name}, {qa_file.name}, {sums.name}')
