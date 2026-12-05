"""Physical-tap smoke checks for the connected 1280x2772 Redmi, using only Luma's debug editor."""
import argparse
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--serial",required=True,help="ADB serial of the test device")
parser.add_argument("--adb",default="adb",help="ADB executable (default: adb on PATH)")
device_options=parser.parse_args()
from pathlib import Path
import json,re,subprocess,time,sys,shlex,xml.etree.ElementTree as ET
sys.stdout.reconfigure(encoding="utf-8")

ROOT=Path(__file__).resolve().parents[1]
ADB=device_options.adb
SERIAL=device_options.serial
results=[]
mode="letters"
UNIT=1280/375
ROW=54*UNIT
FOOT=66*UNIT
Y1=2772-FOOT-3.5*ROW
YSPACE=2772-FOOT-.5*ROW
YFOOT=2772-FOOT/2
def adb(*args):
    p=subprocess.run([ADB,"-s",SERIAL,*map(str,args)],capture_output=True,encoding="utf-8",errors="replace",timeout=20)
    if p.returncode or "SecurityException" in p.stderr:
        raise RuntimeError(p.stdout+p.stderr)
    return p.stdout

# Read only the language configuration, never a clipboard/dictionary/typed-content file.
configured=subprocess.run([ADB,"-s",SERIAL,"exec-out","run-as","dev.luma.keyboard","cat","files/datastore/keyboard_settings.preferences_pb"],capture_output=True,check=True).stdout
enabled=next(iter(re.findall(rb'[A-Z_]+(?:\|[A-Z_]+)+',configured)),b'TELEX|VNI|ENGLISH').decode()
def tap(x,y): adb("shell","input","tap",round(x),round(y))
def snapshot():
    adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-smoke.xml")
    xml=ET.fromstring(adb("shell","cat","/data/local/tmp/luma-smoke.xml"))
    for n in xml.iter("node"):
        if n.get("content-desc")=="Luma test editor":
            value=n.get("text","")
            return "" if value=="Văn bản kiểm thử" else value
    raise RuntimeError("Luma test editor is not foreground; stop without interacting with other apps")
def fresh(input_type=131073,expected=None,language="TELEX"):
    global mode
    args=["shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--ei","inputType",input_type,"--ei","orientation",1,"--es","testLanguage",language]
    if expected is not None: args += ["--es","expected",expected]
    output=adb(*args)
    if "Error:" in output: raise RuntimeError(output)
    mode="letters";time.sleep(.7);assert snapshot()==""
def key(value):
    global mode
    if value==" ": tap(640,YSPACE);return
    if value=="DELETE":tap(1200,Y1+2*ROW);return
    if value=="LANG":tap(40*UNIT,YFOOT);return
    if value=="SHIFT":tap(80,Y1+2*ROW);return
    if value=="MODE":tap(80,YSPACE);mode="numbers" if mode=="letters" else "letters";return
    if value.isdigit():
        if mode!="numbers":key("MODE")
        index="1234567890".index(value);tap((index+.5)*128,Y1);return
    if mode!="letters":key("MODE")
    for row,letters in enumerate(["qwertyuiop","asdfghjkl","zxcvbnm"]):
        if value in letters:
            i=letters.index(value)
            x=(i+.5)*128 if row==0 else 64+(i+.5)*128 if row==1 else (2+i)*128
            tap(x,Y1+row*ROW);return
    raise ValueError(value)
def type_keys(text):
    for c in text:key(c)
def record(name,expected=None,predicate=None):
    actual=snapshot()
    passed=actual==expected if predicate is None else predicate(actual)
    results.append({"check":name,"passed":bool(passed),"actual":actual,"expected":expected})
    print(json.dumps(results[-1],ensure_ascii=False),flush=True)
    if not passed:
        # snapshot() above verifies the dedicated editor is foreground.
        raw=subprocess.run([ADB,"-s",SERIAL,"exec-out","screencap","-p"],capture_output=True,check=True).stdout
        (ROOT/f"work/redmi-smoke-failure-{len(results)}.png").write_bytes(raw)

if "--extra" in sys.argv:
    try:
        fresh();type_keys("bbbbbbbb")
        adb("shell","input","swipe",1200,round(Y1+2*ROW),1200,round(Y1+2*ROW),900)
        record("Hold Delete repeats until release",expected="")
        fresh();key("SHIFT");key("SHIFT");type_keys("bbb bbb ");key("SHIFT");type_keys("b ")
        record("Caps Lock persists across words and exits",expected="BBB BBB b ")
        fresh(8194)
        for x,y in [(213,Y1-ROW),(640,Y1-ROW),(213,Y1+2*ROW),(640,Y1),(640,Y1+2*ROW)]:tap(x,y)
        record("Decimal keypad enters 12.50",expected="12.50")
        fresh(18,expected="1234")
        for x,y in [(213,Y1-ROW),(640,Y1-ROW),(1067,Y1-ROW),(213,Y1)]:tap(x,y)
        adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-smoke.xml")
        tree=ET.fromstring(adb("shell","cat","/data/local/tmp/luma-smoke.xml"))
        results.append({"check":"PIN literal digits (in-app validation)","passed":any(n.get("content-desc")=="Luma fixture validation" and n.get("text")=="PASS" for n in tree.iter("node"))})
        print(json.dumps(results[-1],ensure_ascii=False),flush=True)
        fresh();type_keys("ab");tap(1140,YSPACE);type_keys("c ")
        record("Multiline Return inserts newline",predicate=lambda s:s.lower()=="ab\nc ")
        fresh(17);type_keys("coffee")
        record("URL disables Vietnamese transformations and capitalization",expected="coffee")
        fresh()
        adb("shell","input","motionevent","DOWN",128,round(Y1+ROW));time.sleep(.5)
        # Eleven alternatives now fill 1280 px; Á is the third cell.
        adb("shell","input","motionevent","MOVE",291,round(Y1+ROW))
        adb("shell","input","motionevent","UP",291,round(Y1+ROW))
        record("Hold vowel and slide selects accented alternative",expected="Á")
        fresh()
    except Exception as e:
        results.append({"check":"extra harness","passed":False,"error":str(e)})
        print(json.dumps(results[-1],ensure_ascii=False),flush=True)
    finally:
        (ROOT/"work/redmi-extra-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf-8")
        print(f"EXTRA RESULT {sum(r['passed'] for r in results)}/{len(results)} passed",flush=True)
    raise SystemExit(0)

if "--benchmark" in sys.argv:
    fresh()
    adb("shell","dumpsys","gfxinfo","dev.luma.keyboard","reset")
    started=time.perf_counter()
    type_keys("xin chaof bajn "*8)
    elapsed=time.perf_counter()-started
    stats=adb("shell","dumpsys","gfxinfo","dev.luma.keyboard")
    (ROOT/"work/redmi-typing-gfx.txt").write_text(stats,encoding="utf-8")
    actual=snapshot()
    report={"check":"repeated Telex sentence","passed":actual.lower()=="xin chào bạn "*8,"keystrokes":len("xin chaof bajn "*8),"adb_wall_seconds":elapsed,"note":"ADB command time is not finger-to-screen latency"}
    (ROOT/"work/redmi-typing-result.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
    print(json.dumps(report,ensure_ascii=False),flush=True)
    for line in stats.splitlines():
        if any(term in line for term in ["Total frames rendered:","Janky frames:","90th percentile:","95th percentile:","99th percentile:"]):print(line)
    fresh()
    raise SystemExit(0)

try:
    assert "1280x2772" in adb("shell","wm","size"),"Device geometry differs"
    fresh();type_keys("tieengs vieetj ")
    record("Telex sentence, composition and space",predicate=lambda s:s.lower()=="tiếng việt ")
    fresh();type_keys("hoas");key("DELETE");type_keys("f ")
    record("Delete undoes tone, then retone",predicate=lambda s:s.lower()=="hòa ")
    fresh(language="VNI");type_keys("tieng61")
    if mode!="letters":key("MODE")
    key(" ");record("VNI numeric modifiers",predicate=lambda s:s.lower()=="tiếng ")
    fresh(language="ENGLISH");type_keys("coffee ")
    record("English does not apply Telex",predicate=lambda s:s.lower()=="coffee ")
    fresh();type_keys("abc");key(" ");key(" ")
    record("Double-space period",predicate=lambda s:s.lower()=="abc. ")
    fresh();type_keys("abc");before=snapshot()
    adb("shell","input","swipe",640,round(YSPACE),480,round(YSPACE),1000)
    key("x");key(" ")
    record("Space hold moves cursor without inserting a space",predicate=lambda s:s.replace("x","").replace("X","").replace(" ","")==before and s.lower().index("x")<len(before))
    fresh();tap(230,YSPACE);time.sleep(.3);tap(80,Y1)
    record("Emoji panel inserts Unicode",expected="😀")
    tap(1150,YFOOT);record("Emoji Delete removes whole grapheme",expected="")
    # Leave panel before changing editor type; password hides composition and emoji.
    tap(120,YFOOT)
    fresh(129,expected="passwoord123");type_keys("passwoord123")
    adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-smoke.xml")
    validation=ET.fromstring(adb("shell","cat","/data/local/tmp/luma-smoke.xml"))
    passed=any(n.get("content-desc")=="Luma fixture validation" and n.get("text")=="PASS" for n in validation.iter("node"))
    results.append({"check":"Password remains literal (in-app comparison; value stays masked)","passed":passed})
    print(json.dumps(results[-1],ensure_ascii=False),flush=True)
    if mode!="letters":key("MODE")
    fresh(33);type_keys("coffee")
    record("Email remains literal",expected="coffee")
    # Return from English to Telex for the user's next session.
    fresh()
except Exception as e:
    results.append({"check":"harness","passed":False,"error":str(e)})
    print(json.dumps(results[-1],ensure_ascii=False),flush=True)
finally:
    (ROOT/"work/redmi-smoke-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf-8")
    adb("shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testEnabledLanguages",shlex.quote(enabled),"--es","testLanguage","TELEX","--ei","orientation",1)
    print(f"RESULT {sum(r['passed'] for r in results)}/{len(results)} passed",flush=True)
