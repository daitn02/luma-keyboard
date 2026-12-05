"""Preference behavior on the user's Redmi. Only Luma's debug editor, restores default options."""
import argparse
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--serial",required=True,help="ADB serial of the test device")
parser.add_argument("--adb",default="adb",help="ADB executable (default: adb on PATH)")
device_options=parser.parse_args()
import subprocess,time,json,base64,xml.etree.ElementTree as ET
from pathlib import Path
ADB=device_options.adb
ROOT=Path(__file__).resolve().parents[1]
R=[];U=1280/375;ROW=54*U;Y=2772-66*U-3.5*ROW;SPACE=2772-66*U-.5*ROW
def adb(*args):return subprocess.run([ADB,"-s",device_options.serial,*map(str,args)],capture_output=True,encoding="utf-8",check=True,timeout=25).stdout
def tap(x,y):adb("shell","input","tap",round(x),round(y))
def fresh(options,kind=131073):
    encoded=base64.b64encode(json.dumps(options).encode()).decode()
    adb("shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testLanguage","TELEX","--ei","orientation",1,"--ei","inputType",kind,"--es","testOptions",encoded);time.sleep(.8)
def text():
    adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-options.xml")
    return next(n.get("text","") for n in ET.fromstring(adb("shell","cat","/data/local/tmp/luma-options.xml")).iter("node") if n.get("content-desc")=="Luma test editor")
def record(name,expected):
    value=text();R.append(dict(check=name,passed=value==expected,actual=value));print(json.dumps(R[-1]),flush=True)
original=adb("shell","settings","get","secure","default_input_method").strip()
try:
    adb("shell","ime","set","dev.luma.keyboard/.ime.LumaInputMethodService")
    fresh(dict(numberRow=True));tap(64,Y-ROW);tap(192,Y-ROW);tap(320,Y-ROW);record("Persistent number row enters 123","123")
    fresh(dict(flickSymbols=True));adb("shell","input","motionevent","DOWN",64,round(Y));adb("shell","input","motionevent","MOVE",64,round(Y+100));adb("shell","input","motionevent","UP",64,round(Y+100));record("Flick q downward inserts 1 once","1")
    fresh(dict(commaKey=True,periodKey=True,autoSpacePunctuation=True));tap(128,Y+ROW);tap(1280*.29,SPACE);record("Dedicated comma inserts automatic following space","A, ")
finally:
    fresh({})
    adb("shell","ime","set",original)
    (ROOT/"work/redmi-preferences-results.json").write_text(json.dumps(R,ensure_ascii=False,indent=2),encoding="utf-8")
