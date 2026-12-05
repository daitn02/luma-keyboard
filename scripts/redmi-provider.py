"""Real text-service binder check. Restores the user's spell checker and Luma options."""
import argparse
parser=argparse.ArgumentParser(description=__doc__)
parser.add_argument("--serial",required=True,help="ADB serial of the test device")
parser.add_argument("--adb",default="adb",help="ADB executable (default: adb on PATH)")
device_options=parser.parse_args()
import subprocess,time,json,base64,xml.etree.ElementTree as ET
from pathlib import Path
ADB=device_options.adb
ROOT=Path(__file__).resolve().parents[1]
def adb(*args):return subprocess.run([ADB,"-s",device_options.serial,*map(str,args)],capture_output=True,check=True,encoding="utf-8",timeout=30).stdout
keys=["selected_spell_checker","spell_checker_enabled"]
old={key:adb("shell","settings","get","secure",key).strip() for key in keys}
results=[]
try:
    # TextServicesManager uses the flattened short component ID from dumpsys.
    adb("shell","settings","put","secure","selected_spell_checker","dev.luma.keyboard/.ime.LumaSpellCheckerService")
    adb("shell","settings","put","secure","spell_checker_enabled","1")
    time.sleep(.7)
    encoded=base64.b64encode(json.dumps(dict(checkSpelling=True,checkGrammar=True)).encode()).decode()
    adb("shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testOptions",encoded,"--ez","spellProbe","true")
    value="PENDING"
    for _ in range(5):
        time.sleep(.6)
        adb("shell","uiautomator","dump","--compressed","/data/local/tmp/luma-provider.xml")
        tree=ET.fromstring(adb("shell","cat","/data/local/tmp/luma-provider.xml"))
        value=next(n.get("text") for n in tree.iter("node") if n.get("content-desc")=="Luma spelling provider validation")
        if value!="PENDING":break
    results.append(dict(check="Android Luma text-service supplies spelling and grammar flags",passed=value.startswith("PASS"),actual=value))
    print(json.dumps(results[-1]),flush=True)
finally:
    for key,value in old.items():
        if value in ("null",""):adb("shell","settings","delete","secure",key)
        else:adb("shell","settings","put","secure",key,value)
    adb("shell","am","start","-W","-f","0x10008000","-n","dev.luma.keyboard/.debug.EditorFixtureActivity","--es","testOptions",base64.b64encode(b"{}").decode(),"--es","testLanguage","TELEX","--ei","orientation",1)
    (ROOT/"work/redmi-spell-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf-8")
