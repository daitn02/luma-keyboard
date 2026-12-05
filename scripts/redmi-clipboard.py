"""Clipboard paste using synthetic app-local entries; does not read/replace the system clipboard."""
import argparse
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--serial",required=True,help="ADB serial of the test device")
parser.add_argument("--adb",default="adb",help="ADB executable (default: adb on PATH)")
device_options=parser.parse_args()
import subprocess,time,json,base64,uuid,xml.etree.ElementTree as ET
from pathlib import Path
ADB=device_options.adb;ROOT=Path(__file__).resolve().parents[1];R=[]
seed="LumaClip"+uuid.uuid4().hex[:8]
def adb(*a):return subprocess.run([ADB,"-s",device_options.serial,*map(str,a)],capture_output=True,check=True,encoding="utf-8",timeout=25).stdout
def tap(x,y):adb("shell","input","tap",round(x),round(y))
def text():
    adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-clip.xml")
    return next(n.get("text") for n in ET.fromstring(adb("shell","cat","/data/local/tmp/luma-clip.xml")).iter("node") if n.get("content-desc")=="Luma test editor")
def fresh():
    o=base64.b64encode(json.dumps(dict(clipboardEnabled=True)).encode()).decode()
    adb("shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testLanguage","TELEX","--ei","orientation",1,"--es","testOptions",o,"--es","clipboardSeed",seed);time.sleep(.8)
    assert text()=="Văn bản kiểm thử"
def record(name):
    v=text();R.append(dict(check=name,passed=v==seed,actual=v));print(json.dumps(R[-1]),flush=True)
original=adb("shell","settings","get","secure","default_input_method").strip()
try:
    adb("shell","ime","set","dev.luma.keyboard/.ime.LumaInputMethodService")
    fresh();tap(213,2772-(216+66+21)*1280/375);record("Clipboard strip pastes full synthetic text")
    fresh();tap(640,2772-33*1280/375);time.sleep(.5);tap(400,2135);record("Clipboard panel pastes selected synthetic text")
finally:
    adb("shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testLanguage","TELEX","--ei","orientation",1,"--es","testOptions",base64.b64encode(b"{}").decode(),"--es","deleteClipboardSeed",seed)
    adb("shell","ime","set",original)
    (ROOT/"work/redmi-clipboard-results.json").write_text(json.dumps(R,ensure_ascii=False,indent=2),encoding="utf-8")
