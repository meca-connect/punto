"""Optional USB test of a disposable isolated copy. Run from the original Windows project."""
import os, subprocess, sys, shutil, tempfile, time, secrets
from pathlib import Path
root=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(root))
import build
if not __debug__:
    raise SystemExit("Run without -O to keep test checks enabled.")
adb=build.tools/'platform-tools/adb.exe'
if not adb.exists():adb=build.sdk/'platform-tools/adb.exe'
if not adb.exists():adb=shutil.which('adb')
if not adb:raise SystemExit('Install Android platform-tools first.')
def usb(*args):
    return subprocess.check_output([str(adb),'-d',*args],text=True,timeout=60).strip()
def shell(*args):
    return usb('shell',*args)
assert 'nomad' in shell('getprop','ro.product.model').lower()
name='mx.punto.probe'+secrets.token_hex(6)
assert not shell('pm','list','packages',name)
with tempfile.TemporaryDirectory(dir=build.build) as tmp:
    os.chdir(tmp)
    try:
        build.build=Path(tmp)/'build'
        build.dist=Path(tmp)/'dist'
        build.dist.mkdir()
        for folder in ('src','res'):shutil.copytree(root/folder,folder)
        for source in (root/'tests/device').glob('*.java'):shutil.copy(source,'src')
        manifest=(root/'AndroidManifest.xml').read_text().replace('package="mx.punto"',f'package="{name}"').replace('".Notebook"','"mx.punto.Notebook"').replace('android:label="Hitch Scroll"','android:label="Hitch Scroll test"')
        # Gesture fixtures use portrait coordinates. Stages 4 and 6 rotate the probe explicitly.
        manifest=manifest.replace('android:screenOrientation="fullSensor"','android:screenOrientation="portrait"')
        Path('AndroidManifest.xml').write_text(manifest)
        f=Path('src/Notebook.java')
        f.write_text(f.read_text(encoding='utf8').replace('setContentView(sheet);','sheet.fast=false;setContentView(sheet);sheet.postDelayed(()->new Smoke(sheet).run(getIntent().getIntExtra("phase",0)),300);'),encoding='utf8')
        build.apk()
        result=usb('install',str(build.dist/'Punto.apk'))
        if 'Success' not in result:raise RuntimeError(result)
        try:
            for phase in (1,2,3,6,4,5):
                shell('am','start','-W','-n',name+'/mx.punto.Notebook','--ei','phase',str(phase))
                pid=shell('pidof',name)
                assert pid.isdecimal(), 'Test not running'
                for attempt in range(46):
                    time.sleep(0.35)
                    out=usb('logcat','--pid='+pid,'-d','-s','PuntoCheck:I','AndroidRuntime:E','Punto:I')
                    if 'FAIL' in out or 'PASS' in out or 'FATAL EXCEPTION' in out:break
                print(out)
                assert 'PASS '+str(phase) in out
                shell('am','force-stop',name)
        finally:
            print('Remove isolated probe',usb('uninstall',name))
    finally:
        os.chdir(root)
