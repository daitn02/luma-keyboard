"""Synthetic image handoff and native offline decoder. Never opens microphone/real clipboard."""
import argparse
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--serial",required=True,help="ADB serial of the test device")
parser.add_argument("--adb",default="adb",help="ADB executable (default: adb on PATH)")
device_options=parser.parse_args()
import subprocess,time,json,base64,xml.etree.ElementTree as ET
from pathlib import Path
ADB=device_options.adb;ROOT=Path(__file__).resolve().parents[1];R=[]
def adb(*args):return subprocess.run([ADB,"-s",device_options.serial,*map(str,args)],capture_output=True,check=True,encoding="utf-8",timeout=30).stdout
def fresh(options={},**extras):
    args=["shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testLanguage","TELEX","--ei","orientation",1,"--es","testOptions",base64.b64encode(json.dumps(options).encode()).decode()]
    for k,v in extras.items():args += ["--ez",k,str(v).lower()]
    adb(*args);time.sleep(.9)
def status(label):
    adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-media.xml")
    return next(n.get("text") for n in ET.fromstring(adb("shell","cat","/data/local/tmp/luma-media.xml")).iter("node") if n.get("content-desc")==label)
def shot(name):
    top=adb("shell","dumpsys","activity","activities")
    assert "topResumedActivity" in top and any("topResumedActivity" in s and "dev.luma.keyboard" in s for s in top.splitlines())
    (ROOT/"work"/name).write_bytes(subprocess.run([ADB,"-s",device_options.serial,"exec-out","screencap","-p"],capture_output=True,check=True).stdout)
original=adb("shell","settings","get","secure","default_input_method").strip()
try:
    adb("shell","ime","set","dev.luma.keyboard/.ime.LumaInputMethodService")
    fresh(dict(clipboardEnabled=True),imageReceiverProbe=True)
    # First candidate is the newly created synthetic PNG, without touching system clipboard.
    adb("shell","input","tap",200,1739);time.sleep(.4)
    v=status("Luma image receiver validation")
    R.append(dict(check="Clipboard PNG reaches an image/png InputConnection receiver",passed=v.startswith("PASS"),actual=v));print(json.dumps(R[-1]),flush=True)
    adb("shell","input","tap",640,2659);time.sleep(.5);shot("redmi-v02-image.png")
    fresh(voiceProbe=True)
    v="PENDING"
    for _ in range(12):
        v=status("Luma offline voice validation")
        if v.startswith(("PASS","MODEL_PASS","FAIL")):break
        time.sleep(.5)
    R.append(dict(check="Vosk Vietnamese native model and PCM decoder initialize without microphone",passed=v.startswith(("PASS","MODEL_PASS")),actual=v,note="Silence/model validation only; not live speech accuracy"));print(json.dumps(R[-1]),flush=True)
finally:
    fresh()
    adb("shell","ime","set",original)
    (ROOT/"work/redmi-media-voice-results.json").write_text(json.dumps(R,ensure_ascii=False,indent=2),encoding="utf-8")
