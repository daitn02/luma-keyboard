"""Correction and undo in the dedicated fixture; restores IME/options and removes only test dictionary entry."""
import argparse
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--serial",required=True,help="ADB serial of the test device")
parser.add_argument("--adb",default="adb",help="ADB executable (default: adb on PATH)")
device_options=parser.parse_args()
import subprocess,time,json,base64,xml.etree.ElementTree as ET
from pathlib import Path
ADB=device_options.adb;ROOT=Path(__file__).resolve().parents[1]
U=1280/375;ROW=54*U;Y=2772-66*U-3.5*ROW;SPACE=2772-66*U-.5*ROW;R=[]
def adb(*a):return subprocess.run([ADB,"-s",device_options.serial,*map(str,a)],capture_output=True,check=True,encoding="utf-8",timeout=25).stdout
def tap(x,y):adb("shell","input","tap",round(x),round(y))
def fresh(options,**extras):
    a=["shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testLanguage","ENGLISH","--ei","orientation",1,"--es","testOptions",base64.b64encode(json.dumps(options).encode()).decode()]
    for k,v in extras.items():a += ["--es",k,v]
    adb(*a);time.sleep(.9)
def typing(text):
    for c in text:
        if c==" ":tap(640,SPACE);continue
        for row,letters in enumerate(["qwertyuiop","asdfghjkl","zxcvbnm"]):
            if c in letters:
                i=letters.index(c);x=(i+.5)*128 if row==0 else 64+(i+.5)*128 if row==1 else (i+2)*128;tap(x,Y+row*ROW);break
def record(name,expected):
    adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-correct.xml")
    v=next(n.get("text") for n in ET.fromstring(adb("shell","cat","/data/local/tmp/luma-correct.xml")).iter("node") if n.get("content-desc")=="Luma test editor")
    R.append(dict(check=name,passed=v==expected,actual=v));print(json.dumps(R[-1]),flush=True)
original=adb("shell","settings","get","secure","default_input_method").strip()
try:
    adb("shell","ime","set","dev.luma.keyboard/.ime.LumaInputMethodService")
    fresh(dict(autoCorrection=True));typing("helo ");record("Auto-correct Helo at word boundary","Hello ")
    tap(1200,Y+2*ROW);record("Delete restores original typo after correction","Helo")
    fresh(dict(autoCorrection=False));typing("helo ");record("Disabled auto-correction preserves typed word","Helo ")
    fresh({},dictionaryWord="LumaPhrase",dictionaryShortcut="btw");typing("btw ");record("Personal shortcut expands at space","LumaPhrase ")
finally:
    adb("shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testLanguage","TELEX","--es","testOptions",base64.b64encode(b"{}").decode(),"--ez","deleteTestDictionary","true","--ei","orientation",1)
    adb("shell","ime","set",original)
    (ROOT/"work/redmi-correction-results.json").write_text(json.dumps(R,ensure_ascii=False,indent=2),encoding="utf-8")
