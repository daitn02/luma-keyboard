"""Real-device checks in Luma's debug fixture only. Restores night mode and portrait lock."""
import argparse
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--serial",required=True,help="ADB serial of the test device")
parser.add_argument("--adb",default="adb",help="ADB executable (default: adb on PATH)")
device_options=parser.parse_args()
import io,json,subprocess,time,sys,xml.etree.ElementTree as ET
from pathlib import Path
from PIL import Image
ROOT=Path(__file__).resolve().parents[1]
ADB=device_options.adb
SERIAL=device_options.serial
results=[]
sys.stdout.reconfigure(encoding="utf-8")
def adb(*args):
    p=subprocess.run([ADB,"-s",SERIAL,*map(str,args)],capture_output=True,timeout=30)
    if p.returncode:raise RuntimeError(p.stderr.decode(errors="replace"))
    return p.stdout.decode("utf-8",errors="replace")
def shot(name=None):
    raw=subprocess.run([ADB,"-s",SERIAL,"exec-out","screencap","-p"],capture_output=True,check=True,timeout=20).stdout
    if name:(ROOT/"work"/name).write_bytes(raw)
    return Image.open(io.BytesIO(raw)).convert("RGB")
def tree():
    adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-expanded.xml")
    return ET.fromstring(adb("shell","cat","/data/local/tmp/luma-expanded.xml"))
def text():
    for n in tree().iter("node"):
        if n.get("content-desc")=="Luma test editor":
            value=n.get("text","");return "" if value=="Văn bản kiểm thử" else value
    raise RuntimeError("Dedicated Luma fixture is not foreground")
def fresh(language="TELEX",orientation=1,**extras):
    args=["shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testLanguage",language,"--ez","systemTheme","true","--ei","orientation",orientation]
    for key,value in extras.items():args += ["--ei" if isinstance(value,int) else "--es",key,value]
    adb(*args);time.sleep(.7);text()
def tap(x,y):adb("shell","input","tap",round(x),round(y))
def geometry():
    im=shot();w,h=im.size;land=w>h;unit=3.25 if land else w/375
    bg=im.getpixel((w-2,h-5))
    windowLeft=next((x for x in range(w) if im.getpixel((x,h-5))==bg),0)
    board=min(w-windowLeft,620*3.25);left=windowLeft+(w-windowLeft-board)/2
    row=(36 if land else 54)*unit;footer=(30 if land else 66)*unit;header=(32 if land else 42)*unit
    y=h-footer-3.5*row
    return dict(w=w,h=h,unit=unit,left=left,board=board,row=row,footer=footer,header=header,y=y)
def point(c,g,rows=None):
    rows=rows or ["qwertyuiop","asdfghjkl","zxcvbnm"]
    if c==" ":return g["left"]+g["board"]*.5,g["h"]-g["footer"]-g["row"]*.5
    for row,letters in enumerate(rows):
        if c not in letters:continue
        i=letters.index(c)
        x=((i+.5)/len(letters) if row==0 else (1-len(letters)/len(rows[0]))/2+(i+.5)/len(rows[0]) if row==1 else (i+2)/(len(letters)+3))
        return g["left"]+x*g["board"],g["y"]+row*g["row"]
    raise ValueError(c)
def typing(s,g,rows=None):
    for c in s:tap(*point(c,g,rows))
def record(name,passed,actual=None):
    item=dict(check=name,passed=bool(passed))
    if actual is not None:item["actual"]=actual
    results.append(item);print(json.dumps(item,ensure_ascii=False),flush=True)
night=adb("shell","cmd","uimode","night").strip().split()[-1]
try:
    fresh("TELEX",-1);g=geometry();typing("xin ",g)
    adb("shell","wm","user-rotation","lock",1);time.sleep(.7);g=geometry()
    typing("chaof ",g);actual=text();record("Live portrait-to-landscape keeps editor text and accepts Telex",actual.lower()=="xin chào ",actual)
    shot("redmi-landscape-dark.png")
    record("Landscape keyboard leaves editor visible and avoids fullscreen",g["w"]>g["h"] and "mFullscreenMode=false" in adb("shell","dumpsys","input_method"))
    adb("shell","cmd","uimode","night","no");time.sleep(.7)
    im=shot("redmi-landscape-light.png");record("System light theme updates visible keyboard",im.getpixel((im.width-2,im.height-5))==(213,215,223))
    adb("shell","cmd","uimode","night","yes");time.sleep(.7)
    im=shot();record("System dark theme updates visible keyboard",im.getpixel((im.width-2,im.height-5))==(51,51,51))
    adb("shell","wm","user-rotation","lock",0);time.sleep(.7)
    actual=text();record("Rotating back preserves text",actual.lower()=="xin chào ",actual)
    fresh("JAPANESE_HIRAGANA");g=geometry();typing("konnichiha ",g)
    actual=text();record("Japanese Romaji converts to Hiragana",actual=="こんにちは",actual)
    fresh("RUSSIAN");g=geometry();rows=["йцукенгшщзх","фывапролджэ","ячсмитьбю"]
    typing("привет ",g,rows);actual=text();record("Russian Cyrillic layout enters real letters",actual.lower()=="привет ",actual)
    fresh("CHINESE_PINYIN");g=geometry();typing("nihao",g);time.sleep(.5)
    tap(g["left"]+(g["board"]-36*g["unit"])/6,g["y"]-g["row"]*.5-g["header"]*.5)
    actual=text();record("Chinese Pinyin candidate commits Hanzi",actual=="你好",actual)
    shot("redmi-pinyin.png")
    fresh("ENGLISH");g=geometry()
    for action,c in [("DOWN","h"),("MOVE","e"),("MOVE","l"),("MOVE","o"),("UP","o")]:
        x,y=point(c,g);adb("shell","input","motionevent",action,round(x),round(y))
    time.sleep(.5);actual=text();record("Glide h-e-l-o decodes a dictionary word",actual.lower()=="hello",actual)
    shot("redmi-glide.png")
    tap(g["left"]+g["board"]*.94,g["y"]+2*g["row"])
    record("Delete removes unaccepted glide word",text()=="")
finally:
    adb("shell","cmd","uimode","night",night if night in ("yes","no","auto") else "yes")
    adb("shell","wm","user-rotation","lock",0)
    fresh("TELEX")
    (ROOT/"work/redmi-expanded-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf-8")
    print(f"EXPANDED RESULT {sum(r['passed'] for r in results)}/{len(results)} passed",flush=True)
