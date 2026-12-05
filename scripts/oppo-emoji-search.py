"""Focused OPPO PLG110 1080x2354/density480 emoji checks; synthetic fixture only."""
import subprocess,time,json,xml.etree.ElementTree as ET,sys
from pathlib import Path
import argparse
parser=argparse.ArgumentParser();parser.add_argument('--serial',required=True);args=parser.parse_args()
sys.stdout.reconfigure(encoding='utf-8')
A=[r'C:\DevTools\android-sdk\platform-tools\adb.exe','-s',args.serial];R=[]
def a(*s):return subprocess.check_output(A+list(map(str,s)),encoding='utf-8')
def tap(x,y):a('shell','input','tap',round(x),round(y))
def value():
 a('shell','uiautomator','dump','--compressed','/data/local/tmp/luma-emoji.xml')
 n=next(n for n in ET.fromstring(a('shell','cat','/data/local/tmp/luma-emoji.xml')).iter('node')if n.get('content-desc')=='Luma test editor');return n.get('text')
def shot(n):Path('outputs/Luma-oppo-'+n+'.png').write_bytes(subprocess.run(A+['exec-out','screencap','-p'],capture_output=True,check=True).stdout)
def fresh():
 a('shell','am','start','-W','-f','0x10008000','-n','dev.luma.keyboard/.debug.EditorFixtureActivity','--es','testLanguage','TELEX','--ei','orientation',1);time.sleep(1.2)
def record(n,v):R.append(dict(check=n,passed=bool(v)));print(json.dumps(R[-1]),flush=True)
def typing(text):
 for c in text:
  for row,s in enumerate(['qwertyuiop','asdfghjkl','zxcvbnm']):
   if c in s:
    i=s.index(c);x=(i+.5)*108 if row==0 else 54+(i+.5)*108 if row==1 else(i+2)*108;tap(x,1487+row*155.52);break
fresh();tap(200,1954);time.sleep(.3);shot('emoji-grid')
tap(540,1338);time.sleep(.3);typing('heart');shot('emoji-search-heart');record('Search keyword stays out of editor',value()=='Văn bản kiểm thử')
tap(67,1332);record('English heart search inserts red heart',value()=='❤️')
tap(1010,1182);time.sleep(.3);tap(135,2127);time.sleep(.3);shot('emoji-return-letters')
fresh();tap(200,1954);tap(540,1338);typing('cuoi');shot('emoji-search-vietnamese');record('Vietnamese unaccented search stays in panel',value()=='Văn bản kiểm thử')
tap(67,1332);v=value();record('Vietnamese search inserts an emoji',v!='Văn bản kiểm thử'and'cuoi'not in v and len(v)<8)
Path('docs/qa/oppo-emoji-results.json').write_text(json.dumps(R,indent=2),encoding='utf-8')
