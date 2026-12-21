import sys,os,subprocess,zipfile,pathlib,hashlib
sys.path.insert(0,os.path.join(os.path.dirname(os.path.abspath(__file__)),'build-tools'))
import build_os3 as b
b.ROOT=os.path.dirname(os.path.abspath(__file__)); os.chdir(b.ROOT); b.SRC=b.ROOT+'/src/main'; b.BUILD=b.ROOT+'/build'; b.ANDROID_JAR=os.path.join(b.ROOT,'deps/android-classes.jar'); b.ANDROID_FULL=os.path.join(b.ROOT,'deps/android-api35.jar'); b.DEPS=os.path.join(b.ROOT,'deps')
run=b.run
def step(cmd,**kw):
 if cmd[0]=='aapt2':raise StopIteration
 if cmd[0].endswith('javac'):
  f=pathlib.Path(cmd[-1]); f.write_text(f.read_text().replace('1.1.8-os3','1.1.8-os3-v31').replace('x'*64,hashlib.sha256(b''.join(p.read_bytes() for p in sorted(pathlib.Path('src').rglob('*.java')))).hexdigest()))
 run(cmd,**kw)
b.run=step
try:b.main()
except StopIteration:pass
with zipfile.ZipFile('rollback-v30.apk') as z,zipfile.ZipFile('raw.apk','w') as out:
 for e in z.infolist():
  if e.filename.endswith(('.SF','.RSA','MANIFEST.MF')):continue
  out.writestr(e,pathlib.Path('build/dex/classes.dex').read_bytes() if e.filename=='classes.dex' else z.read(e))
subprocess.run(['zipalign','-f','4','raw.apk','MiAppXSpace-v31-unsigned-aligned.apk'],check=True)
print('Unsigned aligned APK: MiAppXSpace-v31-unsigned-aligned.apk')
