"""Explicit, short on-device microphone level test. No recording files or network permission."""
from pathlib import Path
import secrets, subprocess, sys, tempfile, time, zipfile, shutil
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import build as b

adb = next((p for p in (b.tools/'platform-tools/adb.exe', b.sdk/'platform-tools/adb.exe') if p.exists()), shutil.which('adb'))
def usb(*args):
    return subprocess.check_output([str(adb), '-d', *args], text=True, timeout=60).strip()

name = 'mx.punto.levels' + secrets.token_hex(6)
if 'nomad' not in usb('shell','getprop','ro.product.model').lower() or usb('shell','pm','list','packages',name):
    raise SystemExit('Connect one Nomad over USB.')
with tempfile.TemporaryDirectory(dir=b.build) as temp:
    d=Path(temp)
    manifest=d/'AndroidManifest.xml'
    manifest.write_text(f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{name}">
    <uses-sdk android:minSdkVersion="26" android:targetSdkVersion="30"/>
    <uses-permission android:name="android.permission.RECORD_AUDIO"/>
    <application android:allowBackup="false" android:label="Microphone test">
    <activity android:name=".Levels" android:exported="true"/></application></manifest>''')
    src=d/'Levels.java'
    src.write_text('package '+name+''';
import android.media.*;
public final class Levels extends android.app.Activity {
    public void onCreate(android.os.Bundle state){
        super.onCreate(state);
        android.widget.TextView msg=new android.widget.TextView(this);
        msg.setGravity(17);msg.setTextSize(28);msg.setText("Microphone level test\\n2 seconds");
        setContentView(msg);
        msg.postDelayed(()->new Thread(()->measure()).start(),500);
    }
    void measure(){
        int rate=48000,mono=AudioFormat.CHANNEL_IN_MONO,pcm=AudioFormat.ENCODING_PCM_16BIT;
        AudioRecord mic=new AudioRecord(MediaRecorder.AudioSource.MIC,rate,mono,pcm,
            Math.max(8192,AudioRecord.getMinBufferSize(rate,mono,pcm)));
        short[] block=new short[800];
        long energy=0;
        int count=0,peak=0;
        try{
            android.util.Log.i("PuntoLevels","State="+mic.getState());
            mic.startRecording();
            android.util.Log.i("PuntoLevels","Recording="+mic.getRecordingState()+" device="+(mic.getRoutedDevice()==null?-1:mic.getRoutedDevice().getType()));
            while(count<2*rate){
                int n=mic.read(block,0,block.length);
                if(n<=0)break;
                for(int i=0;i<n;i++){
                    int value=block[i];
                    energy+=value*value;
                    peak=Math.max(peak,Math.abs(value));
                }
                count+=n;
            }
            mic.stop();
        }finally{mic.release();java.util.Arrays.fill(block,(short)0);}
        android.util.Log.i("PuntoLevels","Samples="+count+" peak="+peak+" rms="+Math.sqrt(energy/(double)Math.max(1,count)));
    }
}''')
    b.run(b.javac,'--release','8','-classpath',b.platform,'-d',d,src)
    b.run(b.java,'-cp',b.bt/'lib/d8.jar','com.android.tools.r8.D8','--min-api','26','--lib',b.platform,'--output',d,*d.rglob('*.class'))
    base=d/'test.apk'
    b.run(b.bt/'aapt2.exe','link','-I',b.platform,'--manifest',manifest,'-o',base)
    with zipfile.ZipFile(base,'a') as z:z.write(d/'classes.dex','classes.dex')
    b.run(b.java,'-jar',b.bt/'lib/apksigner.jar','sign','--ks',b.tools/'punto-local.p12',
          '--ks-pass','file:'+str(b.tools/'signing.secret'),'--v4-signing-enabled','false',base)
    if 'Success' not in usb('install','-g',str(base)):raise RuntimeError('Install failed')
    try:
        usb('shell','input','keyevent','KEYCODE_WAKEUP')
        usb('shell','am','start','-W','-n',name+'/.Levels')
        pid=usb('shell','pidof',name)
        for _ in range(13):
            time.sleep(1)
            out=usb('logcat','--pid='+pid,'-d','-s','PuntoLevels:I','AndroidRuntime:E','AudioRecord:E')
            if 'Samples=' in out or 'FATAL EXCEPTION' in out:break
        print(out)
        if 'Samples=96000 ' not in out or 'peak=0 ' in out:raise RuntimeError('No full input signal')
    finally:
        print('Remove microphone test',usb('uninstall',name))
