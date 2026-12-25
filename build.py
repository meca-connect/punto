"""Local Windows build. Set JAVA_HOME, ANDROID_HOME and RUST_SYSROOT, or use the local cache."""
import hashlib, os, re, shutil, subprocess, sys, zipfile, secrets
from pathlib import Path
root = Path(__file__).resolve().parent
os.chdir(root)
tools = root/'.tools'
build = root/'build'
dist = root/'dist'
for folder in (build,dist):
    folder.mkdir(exist_ok=True)
def setting(key, default):
    return Path(os.environ.get(key) or default)
jdk = setting('JAVA_HOME',next((tools/'java').glob('jdk*'), tools/'jdk'))
sdk = setting('ANDROID_HOME',tools)
bt = sdk/'build-tools/35.0.0'
if not bt.exists(): bt = sdk/'android-15'
platform = sdk/'platforms/android-35/android.jar'
if not platform.exists(): platform = sdk/'android-35/android.jar'
rust = setting('RUST_SYSROOT',tools/'rust')
os.environ['PATH']=str(rust/'bin')+os.pathsep+str(jdk/'bin')+os.pathsep+os.environ['PATH']
java, javac = jdk/'bin/java.exe',jdk/'bin/javac.exe'
lld = rust/'lib/rustlib/x86_64-pc-windows-msvc/bin/rust-lld.exe'
def run(*args):
    subprocess.run([str(x) for x in args],check=True)
def native(abi,target):
    folder=build/'lib'/abi
    folder.mkdir(exist_ok=True,parents=True)
    obj=folder/'punto.o'
    run(rust/'bin/rustc.exe','src/ink.rs','--crate-type=lib','--emit=obj','--edition=2021',
        '--target',target,'-C','opt-level=3','-C','panic=abort','-C','relocation-model=pic','-o',obj)
    if abi=='host':
        run(lld,'-flavor','link','/dll','/noentry','/nodefaultlib','/machine:x64',
            '/export:Java_mx_punto_Ink_sample','/out:'+str(folder/'punto.dll'),obj)
    else:
        run(lld,'-flavor','gnu','-shared','-soname','libpunto.so','--no-undefined',
            '-z','max-page-size=16384','-z','noexecstack','-z','relro','-z','now',
            '--hash-style=both','--strip-all','-o',folder/'libpunto.so',obj)
def tests():
    native('host','x86_64-pc-windows-msvc')
    classes=build/'test'
    classes.mkdir(exist_ok=True)
    run(javac,'-encoding','UTF-8','-d',classes,'src/Ink.java','src/Paper.java','src/Viewport.java',
        'src/Rub.java','src/Scroll.java','src/Vector.java','src/InkRegions.java',
        'src/UpdateQueue.java','src/ModelPolicy.java',*sorted(Path('tests').glob('*.java')))
    run(java,'-Djava.awt.headless=true','-Djava.library.path=build/lib/host','-ea','-cp',classes,'mx.punto.Check')
def apk():
    abis={'arm64-v8a':'aarch64-linux-android','armeabi-v7a':'armv7-linux-androideabi','x86_64':'x86_64-linux-android'}
    for abi,target in abis.items(): native(abi,target)
    classes=build/'classes'
    classes.mkdir(exist_ok=True)
    for old in classes.rglob('*.class'):old.unlink()
    run(javac,'-encoding','UTF-8','--release','8','-classpath',platform,'-d',classes,*sorted(Path('src').glob('*.java')))
    run(java,'-cp',bt/'lib/d8.jar','com.android.tools.r8.D8','--release','--min-api','26',
        '--lib',platform,'--output',build,*sorted(classes.rglob('*.class')))
    base=build/'base.apk'
    run(bt/'aapt2.exe','compile','--dir','res','-o',build/'res.zip')
    run(bt/'aapt2.exe','link','-I',platform,'--manifest','AndroidManifest.xml',
        '-o',base,build/'res.zip')
    with zipfile.ZipFile(base,'a') as z:
        z.write(build/'classes.dex' ,'classes.dex',compress_type=zipfile.ZIP_DEFLATED)
        for abi in abis:
            rel='lib/'+abi+'/libpunto.so'
            z.write(build/rel,rel,compress_type=zipfile.ZIP_DEFLATED)
    unsigned=build/'unsigned.apk'
    run(bt/'zipalign.exe','-f','4',base,unsigned)
    key=tools/'punto-local.p12'
    password=tools/'signing.secret'
    tools.mkdir(exist_ok=True)
    if not key.exists():
        password.write_text(secrets.token_urlsafe(32),encoding='ascii')
        run(jdk/'bin/keytool.exe','-genkeypair','-storetype','PKCS12','-keystore',key,
            '-storepass:file', password,'-alias','punto','-keyalg','RSA','-keysize','3072',
            '-validity','10000','-dname','CN=Punto Local Development')
    result=dist/'Punto.apk'
    sign=[java,'-jar',bt/'lib/apksigner.jar']
    run(*sign,'sign','--ks',key,'--ks-pass','file:'+str(password),'--v4-signing-enabled','false',
        '--out',result,unsigned)
    run(*sign,'verify','--verbose',result)
    run(bt/'zipalign.exe','-c','4',result)
    info=subprocess.check_output([str(bt/'aapt2.exe'),'dump','badging',str(result)]).decode('utf8')
    assert set(re.findall(r"uses-permission[^:]*: name='([^']+)'",info))=={
        'android.permission.INTERNET','android.permission.ACCESS_WIFI_STATE','android.permission.ACCESS_NETWORK_STATE'}
    assert "mx.punto.Notebook" in info
    with zipfile.ZipFile(result) as z:
        assert z.testzip() is None
        for abi in abis:
            lib=z.read('lib/'+abi+'/libpunto.so')
            assert lib.startswith(b'\x7fELF') and b'Java_mx_punto_Ink_sample\0' in lib
    print('APK verified, Internet and network status only.',result.stat().st_size,'bytes')
    (dist/'Punto.sha256').write_text(hashlib.sha256(result.read_bytes()).hexdigest()+'  Punto.apk\n')
if __name__=='__main__':
    tests()
    if '--test' not in sys.argv:apk()
