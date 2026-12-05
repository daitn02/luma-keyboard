"""Physical IME checks with geometry calibrated from the visible blue Return key.
Uses only Luma's synthetic fixture. Never records audio or reads system clipboard.
"""
import argparse,subprocess,time,io,json,re,base64,shlex,sys,xml.etree.ElementTree as ET
from pathlib import Path
from PIL import Image
sys.stdout.reconfigure(encoding='utf-8')
p=argparse.ArgumentParser();p.add_argument('--serial',required=True);p.add_argument('--tag',default='oppo');p.add_argument('--restore-ime');args=p.parse_args()
ROOT=Path(__file__).resolve().parents[1];ADB=r'C:\DevTools\android-sdk\platform-tools\adb.exe';R=[]
def adb(*a):return subprocess.run([ADB,'-s',args.serial,*map(str,a)],capture_output=True,check=True,encoding='utf-8',timeout=40).stdout
def tap(x,y):adb('shell','input','tap',round(x),round(y))
def tree():
 adb('shell','uiautomator','dump','--compressed','/data/local/tmp/luma-device.xml')
 return ET.fromstring(adb('shell','cat','/data/local/tmp/luma-device.xml'))
def value(label='Luma test editor'):
 t=tree();n=next(n for n in t.iter('node') if n.get('content-desc')==label)
 s=n.get('text','');return '' if s=='Văn bản kiểm thử' else s
def foreground():
 assert any('topResumedActivity' in line and 'dev.luma.keyboard' in line for line in adb('shell','dumpsys','activity','activities').splitlines()),'Stop: Luma fixture is not foreground'
def active_language():
 b=subprocess.check_output([ADB,'-s',args.serial,'exec-out','run-as','dev.luma.keyboard','cat','files/datastore/keyboard_settings.preferences_pb'])
 i=b.find(b'language');m=re.search(rb'(TELEX|VNI|ENGLISH)',b[i:i+35]);return m.group().decode()if m else 'OTHER'
def shot(name=None):
 foreground();raw=subprocess.run([ADB,'-s',args.serial,'exec-out','screencap','-p'],capture_output=True,check=True,timeout=30).stdout
 if name:(ROOT/'outputs'/f'Luma-{args.tag}-{name}.png').write_bytes(raw)
 return Image.open(io.BytesIO(raw)).convert('RGB')
density=int(re.findall(r'(?:Override|Physical) density: (\d+)',adb('shell','wm','density'))[-1])/160
# Fresh install on the OPPO: preserve default Telex/VNI/English after temporary language tests.
restore=args.restore_ime or adb('shell','settings','get','secure','default_input_method').strip()
night=adb('shell','cmd','uimode','night').strip().split()[-1]
rotation=adb('shell','wm','user-rotation').strip()
def fresh(language='TELEX',kind=131073,orientation=1,options=None,**extras):
 a=['shell','am','start','-W','-f','0x10008000','-n','dev.luma.keyboard/.debug.EditorFixtureActivity','--es','testLanguage',language,'--ei','inputType',kind,'--ei','orientation',orientation,'--es','testOptions',base64.b64encode(json.dumps(options or {}).encode()).decode()]
 for k,v in extras.items():a += ['--ez' if isinstance(v,bool) else '--ei' if isinstance(v,int) else '--es',k,str(v).lower() if isinstance(v,bool)else str(v)]
 adb(*a);time.sleep(1.1)
 limit=time.monotonic()+5
 while time.monotonic()<limit:
  if any('topResumedActivity' in line and 'dev.luma.keyboard' in line for line in adb('shell','dumpsys','activity','activities').splitlines()):break
  time.sleep(.15)
 foreground()
def geometry():
 im=shot();w,h=im.size;land=w>h;u=density if land else density*max(.9,min(1.2,min(w,450*density)/(375*density)))
 ys=[y for y in range(int(h*.4),h) if im.getpixel((int(w*.78),y))==(0,122,255)]
 bands=[]
 for y in ys:
  if not bands or y>bands[-1][-1]+1:bands.append([y])
  else:bands[-1].append(y)
 band=next(b for b in reversed(bands) if len(b)>u*10)
 cy=(band[0]+band[-1])/2;row=(36 if land else 54)*u;board=min(w,620*density)
 # Determine left edge of Return from its solid upper fill, away from its white icon.
 blue=[x for y in band for x in range(w) if im.getpixel((x,y))==(0,122,255)]
 left=min(blue)-3*u-.75*board
 bottom=cy+row/2+(30 if land else 66)*u
 return dict(w=w,h=h,u=u,row=row,left=left,board=board,y=cy-3*row,space=cy,foot=bottom-(30 if land else 66)*u/2,bottom=bottom,land=land)
def point(c,g,rows=None):
 if c==' ':return g['left']+.5*g['board'],g['space']
 rows=rows or ['qwertyuiop','asdfghjkl','zxcvbnm']
 for r,letters in enumerate(rows):
  if c not in letters:continue
  i=letters.index(c)
  x=(i+.5)/len(letters) if r==0 else (1-len(letters)/len(rows[0]))/2+(i+.5)/len(rows[0]) if r==1 else (i+2)/(len(letters)+3)
  return g['left']+x*g['board'],g['y']+r*g['row']
 raise ValueError(c)
def typing(s,g,rows=None):
 for c in s:tap(*point(c,g,rows))
def delete(g):tap(g['left']+g['board']*.94,g['y']+2*g['row'])
def record(name,passed,actual=None):
 r=dict(check=name,passed=bool(passed))
 if actual is not None:r['actual']=actual
 R.append(r);print(json.dumps(r,ensure_ascii=False),flush=True)
 if not passed:
  try:shot('failure-'+str(len(R)))
  except AssertionError:pass
def expect(name,s):v=value();record(name,v==s,v)
try:
 adb('shell','ime','set','dev.luma.keyboard/.ime.LumaInputMethodService')
 fresh();g=geometry();typing('vieefs',g);expect('Live Telex tone replacement','Viế')
 fresh();g=geometry();typing('vieef ',g);delete(g);typing('s',g);expect('User example: remove space then s replaces grave tone','Viế')
 fresh(initialText=shlex.quote('viề '));g=geometry();delete(g);typing('s',g);expect('Existing lowercase word reopens without duplicate','viế')
 fresh(initialText=shlex.quote('viề  '));g=geometry();delete(g);delete(g);typing('s',g);expect('Multiple removed spaces still allow tone editing','viế')
 fresh(initialText=shlex.quote('viề '));g=geometry();delete(g);delete(g);expect('Repeated Delete still removes a grapheme','vi')
 fresh(initialText=shlex.quote('đầu viề cuối'));g=geometry()
 for i in range(5):adb('shell','input','keyevent','KEYCODE_DPAD_LEFT')
 typing('s',g);expect('Cursor re-edit preserves prefix and following text','đầu viế cuối')
 fresh('VNI');g=geometry();typing('vie',g);tap(g['left']+.0625*g['board'],g['space']);time.sleep(.15)
 tap(g['left']+.55*g['board'],g['y']);tap(g['left']+.15*g['board'],g['y']);tap(g['left']+.0625*g['board'],g['space']);time.sleep(.15)
 typing(' ',g);delete(g);tap(g['left']+.0625*g['board'],g['space']);time.sleep(.15);tap(g['left']+.05*g['board'],g['y']);tap(g['left']+.0625*g['board'],g['space']);expect('VNI: remove space then 1 replaces tone2','Viế')
 fresh('ENGLISH',initialText=shlex.quote('vieef '));g=geometry();delete(g);typing('s',g);expect('English retains literal suffix','vieefs')
 fresh(kind=33,initialText=shlex.quote('vieef '));g=geometry();delete(g);typing('s',g);expect('Email never reopens Vietnamese text','vieefs')
 fresh(kind=524289,initialText=shlex.quote('viề '));g=geometry();delete(g);typing('s',g);expect('Tone editing independent of app suggestion flag','viế')
 fresh(initialText=shlex.quote('https://example.com '));g=geometry();delete(g);typing('s',g);expect('Inline URL stays literal','https://example.coms')
except Exception as e:record('Vietnamese re-edit harness completed',False,repr(e))
finally:
 try:fresh(testEnabledLanguages=shlex.quote('TELEX|VNI|ENGLISH'))
 finally:
  adb('shell','ime','set','com.google.android.inputmethod.latin/com.android.inputmethod.latin.LatinIME')
  (ROOT/'docs/qa/oppo-vietnamese-reedit-results.json').write_text(json.dumps(R,ensure_ascii=False,indent=2),encoding='utf-8')
 print(f'RESULT {sum(r["passed"]for r in R)}/{len(R)}',flush=True)
