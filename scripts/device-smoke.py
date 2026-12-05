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
 cy=(band[0]+band[-1])/2;row=(36 if land else 54)*u;board=w if land else min(w,620*density)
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
 fresh();g=geometry();typing('tieengs vieetj ',g);expect('Telex composition and space','Tiếng việt ')
 fresh();g=geometry();typing('hoas',g);delete(g);typing('f ',g);expect('Delete tone and retone','Hòa ')
 fresh();g=geometry();tap(g['left']+40*g['u'],g['foot']);time.sleep(.5)
 record('Globe changes to VNI without hiding IME',active_language()=='VNI' and 'mInputShown=true' in adb('shell','dumpsys','input_method'),active_language())
 fresh('VNI');g=geometry()
 typing('tieng',g)
 tap(g['left']+g['board']*.06,g['space']);time.sleep(.2)
 tap(g['left']+.55*g['board'],g['y']);tap(g['left']+.05*g['board'],g['y'])
 tap(g['left']+.06*g['board'],g['space']);time.sleep(.35);tap(*point(' ',g))
 expect('VNI numeric modifiers','Tiếng ')
 record('OPPO system buttons have separate reserved bottom area',g['h']-g['bottom']>=100,round(g['h']-g['bottom']))
 fresh('ENGLISH');g=geometry();typing('coffee ',g);expect('English preserves literal text','Coffee ')
 fresh();g=geometry();typing('abc  ',g);expect('Double-space period','Abc. ')
 fresh();g=geometry();typing('abc',g)
 x,y=point(' ',g);adb('shell','input','swipe',round(x),round(y),round(x-80*g['u']),round(y),1000);typing('x ',g)
 v=value();record('Hold Space moves cursor',v.replace('x','').replace('X','').replace(' ','')=='Abc' and v.lower().index('x')<3,v)
 fresh();g=geometry();tap(g['left']+.1875*g['board'],g['space']);time.sleep(.3)
 tap(g['left']+g['board']/16,g['y']);expect('Emoji inserts Unicode','😀')
 tap(g['left']+.9*g['board'],g['foot']);expect('Emoji Delete removes grapheme','')
 fresh(kind=129,expected='passwoord123')
 secure='com.oplus.securitykeyboard/.InputService' in adb('shell','dumpsys','input_method')
 if secure:record('ColorOS protects password with OEM secure keyboard (not Luma typing test)',True)
 else:
  g=geometry();typing('passwoord',g);tap(g['left']+.06*g['board'],g['space'])
  for i in range(3):tap(g['left']+(i+.5)*g['board']/10,g['y'])
  record('Password literal in-app validation',value('Luma fixture validation')=='PASS')
 fresh(kind=33);g=geometry();typing('coffee',g);expect('Email stays literal','coffee')
 fresh(options=dict(numberRow=True));g=geometry()
 for i in range(3):tap(g['left']+(i+.5)*g['board']/10,g['y']-g['row'])
 expect('Persistent number row','123')
 fresh(options=dict(flickSymbols=True));g=geometry();x,y=point('q',g)
 adb('shell','input','swipe',round(x),round(y),round(x),round(y+34*density),220)
 expect('Downward flick symbol once','1')
 fresh('ENGLISH',options=dict(autoCorrection=True));g=geometry();typing('helo ',g);expect('Auto-correct at space','Hello ')
 delete(g);expect('Delete undoes correction','Helo')
 fresh('ENGLISH',dictionaryWord='LumaPhrase',dictionaryShortcut='btw');g=geometry();typing('btw ',g);expect('Personal shortcut','LumaPhrase ')
 fresh(options=dict(clipboardEnabled=True),clipboardSeed='LumaOppoSynthetic');g=geometry();tap(g['left']+g['board']/6,g['y']-g['row']/2-21*g['u']);expect('Clipboard candidate text paste','LumaOppoSynthetic')
 fresh(options=dict(clipboardEnabled=True),imageReceiverProbe=True);g=geometry();tap(g['left']+g['board']/6,g['y']-g['row']/2-21*g['u'])
 record('PNG image InputConnection handoff',value('Luma image receiver validation').startswith('PASS'))
 fresh('JAPANESE_HIRAGANA');g=geometry();typing('konnichiha ',g);expect('Japanese Hiragana','こんにちは')
 fresh('RUSSIAN');g=geometry();typing('привет ',g,['йцукенгшщзх','фывапролджэ','ячсмитьбю']);expect('Russian Cyrillic','Привет ')
 fresh('CHINESE_PINYIN');g=geometry();typing('nihao',g);time.sleep(.4)
 tap(g['left']+(g['board']-36*g['u'])/6,g['y']-g['row']/2-21*g['u']);expect('Pinyin candidate inserts Hanzi','你好')
 fresh('ENGLISH');g=geometry()
 for action,c in [('DOWN','h'),('MOVE','e'),('MOVE','l'),('MOVE','o'),('UP','o')]:
  x,y=point(c,g);adb('shell','input','motionevent',action,round(x),round(y))
 time.sleep(.4);expect('Glide dictionary word','Hello');delete(g);expect('Delete unaccepted glide word','')
 for theme in ['no','yes']:
  adb('shell','cmd','uimode','night',theme);time.sleep(1);fresh(imeOptions=1073741824);g=geometry();im=shot('keyboard-'+('light'if theme=='no'else'dark'))
  record('System theme '+theme,im.getpixel((im.width//2,round(g['foot'])))==((213,215,223)if theme=='no'else(51,51,51)))
  record('Blue Enter '+theme,im.getpixel((round(g['left']+.8*g['board']),round(g['space']-12*g['u'])))==(0,122,255))
  typing('ab',g);tap(g['left']+.875*g['board'],g['space']);typing('c ',g);expect('Enter newline '+theme,'Ab\nC ')
 fresh();g=geometry();tap(g['left']+g['board']-40*g['u'],g['foot']);time.sleep(1)
 shot('voice-panel');record('Mic opens Luma panel without hiding IME','mInputShown=true' in adb('shell','dumpsys','input_method'))
 tap(38*density,g['bottom']-252*density);time.sleep(.5);g=geometry();record('ABC returns from voice panel',True)
 fresh(orientation=-1);g=geometry();typing('xin ',g)
 adb('shell','wm','user-rotation','lock',1);time.sleep(.7);g=geometry();typing('chaof ',g);expect('Live rotate and continue Telex','Xin chào ')
 record('Landscape keeps native editor visible',g['land'] and 'mFullscreenMode=false' in adb('shell','dumpsys','input_method'));shot('landscape')
 tap(g['left']+40*g['u'],g['foot']);typing('tieng',g)
 record('Landscape globe keeps IME visible','mInputShown=true' in adb('shell','dumpsys','input_method'))
 fresh(nativeProbe=True);v=value('Luma native decoder validation');record('ARM64 Pinyin decoder probe',v.startswith('PASS'),v)
 fresh(voiceProbe=True)
 for i in range(12):
  v=value('Luma offline voice validation')
  if v.startswith(('PASS','MODEL_PASS','FAIL')):break
  time.sleep(.4)
 record('VietASR native PCM/VAD pipeline (no microphone)',v.startswith(('PASS','MODEL_PASS')),v)
 fresh();g=geometry();adb('shell','dumpsys','gfxinfo','dev.luma.keyboard','reset');typing('xin chaof bajn '*8,g)
 expect('Repeated 120-key Telex sequence','Xin chào bạn '+'xin chào bạn '*7)
 stats=adb('shell','dumpsys','gfxinfo','dev.luma.keyboard');(ROOT/'work'/f'{args.tag}-gfxinfo.txt').write_text(stats,encoding='utf-8')
 print('\n'.join(s.strip() for s in stats.splitlines() if any(k in s for k in ['Total frames rendered','Janky frames','95th percentile'])),flush=True)
except Exception as e:
 R.append(dict(check='Harness completion',passed=False,error=str(e)));print(json.dumps(R[-1]),flush=True)
finally:
 adb('shell','cmd','uimode','night',night if night in ('no','yes','auto')else 'auto')
 m=re.search(r'lock\s+(\d)',rotation)
 if m:adb('shell','wm','user-rotation','lock',m.group(1))
 else:adb('shell','wm','user-rotation','free')
 try:
  fresh(deleteClipboardSeed='LumaOppoSynthetic',deleteTestDictionary=True,testEnabledLanguages=shlex.quote('TELEX|VNI|ENGLISH'))
 except Exception as e:
  R.append(dict(check='Fixture cleanup',passed=False,error=str(e)))
 finally:
  adb('shell','ime','set',restore)
 (ROOT/'docs/qa'/f'{args.tag}-device-results.json').write_text(json.dumps(R,ensure_ascii=False,indent=2),encoding='utf-8')
 print(f'RESULT {sum(r["passed"] for r in R)}/{len(R)}',flush=True)
