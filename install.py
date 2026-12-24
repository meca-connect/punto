"""Install only on a single USB-authorized Nomad. Never wipe a previous install."""
from pathlib import Path
import subprocess, hashlib, shutil, re
base=Path(__file__).resolve().parent
adb=base/'.tools/platform-tools/adb.exe'
if not adb.exists():adb=shutil.which('adb')
if not adb:raise SystemExit("Android platform-tools are missing.")
def read(*args):
    return subprocess.check_output([adb,*args],text=True).strip()
apk=base/'dist/Punto.apk'
verify=(base/'dist/Punto.sha256').read_text().split()[0]
if hashlib.sha256(apk.read_bytes()).hexdigest()!=verify:
    raise SystemExit("APK checksum mismatch. Rebuild before installing.")
devices=[s.split() for s in read('devices').splitlines()[1:] if s.strip()]
if len(devices)!=1 or devices[0][1]!='device':
    raise SystemExit("Connect only the Nomad over USB. Turn on Settings > Security & Privacy > Sideloading and approve the USB prompt.")
serial=devices[0][0]
if ':' in serial or serial.startswith('emulator-'):raise SystemExit("Use the USB cable for this installer.")
def prop(key):
    return read('-s',serial,'shell','getprop','ro.product.'+key)
model=' '.join(prop(k) for k in ('model','device','name','manufacturer'))
print('Target:',model)
if not re.search(r'nomad|a6[\s_-]*x2',model,re.I):
    raise SystemExit("Could not identify a Nomad. No install attempted. Check the model above.")
subprocess.run([adb,'-s',serial,'install','-r',apk],check=True)
subprocess.run([adb,'-s',serial,'shell','am','start','-n','mx.punto/.Notebook'],check=True)
print("Hitch Scroll installed. You can switch Sideloading off again.")
