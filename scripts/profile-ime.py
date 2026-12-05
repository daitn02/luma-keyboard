"""Controlled synthetic debug touch benchmark; never records voice or changes refresh/security settings."""
import argparse,subprocess,time,json,re,xml.etree.ElementTree as E
from pathlib import Path
p=argparse.ArgumentParser();p.add_argument('--serial',required=True);p.add_argument('--tag',required=True);p.add_argument('--runs',type=int,default=3);p.add_argument('--interval',type=int,default=80);p.add_argument("--sample-methods",action="store_true");args=p.parse_args()
ROOT=Path(__file__).resolve().parents[1];A=[r'C:\DevTools\android-sdk\platform-tools\adb.exe','-s',args.serial]
def a(*s):return subprocess.run(A+list(map(str,s)),capture_output=True,check=True,encoding='utf-8',timeout=30).stdout
ime=a('shell','settings','get','secure','default_input_method').strip();night=a('shell','cmd','uimode','night').strip().split()[-1]
try:
 a('shell','ime','set','dev.luma.keyboard/.ime.LumaInputMethodService');a('shell','cmd','uimode','night','no')
 a('shell','am','start','-W','-f','0x10008000','-n','dev.luma.keyboard/.debug.EditorFixtureActivity','--es','testLanguage','TELEX','--es','testOptions','e30=','--ei','orientation',1,'--ez','performanceProbe','true','--ei','perfRuns',args.runs,'--ei','perfInterval',args.interval,'--ez','sampleMethods',str(args.sample_methods).lower())
 limit=time.monotonic()+args.runs*(args.interval*.001*120+5)+30
 while time.monotonic()<limit:
  a('shell','uiautomator','dump','--compressed','/data/local/tmp/luma-perf.xml')
  tree=E.fromstring(a('shell','cat','/data/local/tmp/luma-perf.xml'));states=[n.get('text','')for n in tree.iter('node')if n.get('content-desc')=='Luma IME performance validation']
  if not states:raise RuntimeError('Fixture not visible. Unlock device; no taps performed outside Luma.')
  status=states[0]
  if status.startswith('FAIL'):raise RuntimeError(status)
  if status.startswith('PASS'):
   raw=a('shell','run-as','dev.luma.keyboard','cat','files/perf/report.json');report=json.loads(raw)
   assert len(report['runs'])==args.runs and all(r['textCorrect']and r['keys']==120 for r in report['runs']),report
   target=ROOT/'docs/qa'/f'{args.tag}.json';target.write_text(raw,encoding='utf-8')
   print(json.dumps(report,ensure_ascii=False,indent=2),flush=True);break
  print(status,flush=True);time.sleep(1)
 else:raise TimeoutError('Controlled benchmark did not complete')
finally:
 a('shell','cmd','uimode','night',night);a('shell','ime','set',ime)

