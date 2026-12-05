"""Release-only product smoke: no debug fixture, run-as, personal clipboard or microphone capture."""
from pathlib import Path
import subprocess,time,json,re,io,xml.etree.ElementTree as E,sys
from PIL import Image
import argparse
parser=argparse.ArgumentParser();parser.add_argument('--serial',required=True);args=parser.parse_args()
sys.stdout.reconfigure(encoding='utf-8')
A=[r'C:\DevTools\android-sdk\platform-tools\adb.exe','-s',args.serial];ROOT=Path(__file__).resolve().parents[1];R=[];density=3

def adb(*args):return subprocess.run(A+list(map(str,args)),capture_output=True,check=True,encoding='utf-8',timeout=30).stdout

def tap(x,y):adb('shell','input','tap',round(x),round(y))

def tree():
 adb('shell','uiautomator','dump','--compressed','/data/local/tmp/luma-release.xml')
 return E.fromstring(adb('shell','cat','/data/local/tmp/luma-release.xml'))

def node(label):return next(n for n in tree().iter('node')if n.get('content-desc')==label)

def at(n):
 b=list(map(int,re.findall(r'\d+',n.get('bounds'))));tap((b[0]+b[2])/2,(b[1]+b[3])/2)

def product():
 adb('shell','am','start','-W','-f','0x10008000','-n','dev.luma.keyboard/.settings.SettingsActivity');time.sleep(.4)
 at(next(n for n in tree().iter('node')if n.get('text')=='Gõ thử'))
 at(node('Văn bản'));time.sleep(.5)

def value():
 s=node('Văn bản').get('text','');return ''if s=='Văn bản'else s

def clear():
 adb('shell','input','keycombination','113','29');adb('shell','input','keyevent','67');time.sleep(.15)
 assert value()=='','Synthetic editor did not clear'

def shot(name=None):
 assert any('topResumedActivity'in s and'dev.luma.keyboard'in s for s in adb('shell','dumpsys','activity','activities').splitlines()),'Stop: product not foreground'
 raw=subprocess.run(A+['exec-out','screencap','-p'],capture_output=True,check=True).stdout
 if name:(ROOT/'outputs'/('Luma-release-041-'+name+'.png')).write_bytes(raw)
 return Image.open(io.BytesIO(raw)).convert('RGB')

def record(name,passed,actual=None):
 R.append(dict(check=name,passed=bool(passed),actual=actual));print(json.dumps(R[-1],ensure_ascii=False),flush=True)
 if not passed:raise AssertionError(name)

def expect(name,wanted):actual=value();record(name,actual==wanted,actual)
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

night=adb('shell','cmd','uimode','night').strip().split()[-1]
try:
 adb('shell','cmd','uimode','night','no');time.sleep(.5);product();g=geometry()
 typing('tieengs vieetj ',g);expect('Release Telex on real product editor','Tiếng việt ')
 clear();typing('vieef ',g);delete(g);typing('s',g);expect('Release reopen Vietnamese tone after deleting space','Viế')
 clear();tap(g['left']+40*g['u'],g['foot']);time.sleep(.3);tap(g['left']+40*g['u'],g['foot']);time.sleep(.3)
 typing('coffee ',g);expect('Release English and globe switch','Coffee ')
 tap(g['left']+40*g['u'],g['foot']);time.sleep(.3);clear()
 tap(g['left']+.1875*g['board'],g['space']);time.sleep(.3)
 catY=g['bottom']-66*g['u']-4*g['row']-22*density;cell=max(44*density,g['board']/10)
 tap(g['left']+3.5*cell,catY);tap(g['left']+g['board']/16,g['bottom']-66*g['u']-3.5*g['row'])
 expect('Release animal emoji category','🐵')
 tap(g['left']+g['board']*.9,g['foot']);expect('Release grapheme delete','')
 tap(g['left']+g['board']/8,g['foot']);time.sleep(.3);g=geometry();typing('ab',g);tap(g['left']+.875*g['board'],g['space']);typing('c ',g);expect('Release ABC and Return newline','Ab\nC ')
 for theme in ['no','yes']:
  adb('shell','cmd','uimode','night',theme);time.sleep(.8);product();g=geometry();im=shot('keyboard-'+theme)
  record('Release blue Enter '+theme,im.getpixel((round(g['left']+.8*g['board']),round(g['space']-12*g['u'])))==(0,122,255))
 adb('shell','wm','user-rotation','lock','1');time.sleep(.7);product();g=geometry();im=shot('landscape')
 face=(115,115,115)if im.getpixel((im.width//2,round(g['foot'])))==(51,51,51)else(250,250,252)
 xs=[x for x in range(im.width)if im.getpixel((x,round(g['y']+8*g['u'])))==face]
 record('Release landscape spans screen',g['land'] and bool(xs) and min(xs)<=5*g['u'] and max(xs)>=im.width-5*g['u'],dict(width=im.width,firstFace=min(xs),lastFace=max(xs)))
 typing('xin ',g);expect('Release landscape Telex','Xin ')
except Exception as e:
 if not R or R[-1]['passed']:R.append(dict(check='Release harness completion',passed=False,error=repr(e)))
 print(repr(e),flush=True)
finally:
 adb('shell','wm','user-rotation','free');adb('shell','cmd','uimode','night',night)
 adb('shell','ime','set','dev.luma.keyboard/.ime.LumaInputMethodService')
 (ROOT/'docs/qa/oppo-release-0.4.1-results.json').write_text(json.dumps(R,ensure_ascii=False,indent=2),encoding='utf-8')
 print(f'RESULT {sum(r["passed"]for r in R)}/{len(R)}',flush=True)
