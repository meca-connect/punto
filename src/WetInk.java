package mx.punto;

import android.os.Build;
import android.content.Context;
import android.os.IBinder;
import android.os.Parcel;
import android.util.Log;
import java.util.Locale;

/**
 * Optional Nomad firmware ink overlay. The Android ink bitmap is always the
 * authoritative result. This adapter owns no points or persistent settings.
 * See NOTES.md for the references and on-device checks.
 */
final class WetInk {
    private IBinder service;
    private boolean focused, allowed, enabled, failed;
    private final Context context;
    WetInk(Context context){this.context=context;}
    private void automatic(boolean on) {
        try {
            Object display=context.getSystemService("eink");
            if(display==null)return;
            display.getClass().getMethod("enableFullUiAuto",boolean.class).invoke(display,on);
            Log.i("Punto","Requested E Ink auto mode: "+on);
        } catch(Exception unavailable) {
            Log.i("Punto","E Ink auto mode unavailable: "+unavailable.getClass().getSimpleName());
        }
    }
    private static final String PROTOCOL = "android.demo.IMyService";
    static boolean isNomad() {
        String device = (Build.BRAND+" "+Build.MANUFACTURER+" "+Build.MODEL+" "+Build.PRODUCT+
                         " "+Build.DEVICE).toLowerCase(Locale.ROOT);
        return device.contains("supernote") || device.contains("ratta") ||
               device.contains("a6x2") || device.contains("nomad");
    }
    boolean available() { return service!=null && service.isBinderAlive(); }
    boolean painting() { return focused && configured && enabled && available(); }
    private boolean call(int code, int... words) {
        if (!available()) return false;
        Parcel req=Parcel.obtain(), res=Parcel.obtain();
        try {
            req.writeInterfaceToken(PROTOCOL);
            req.writeString("mx.punto");
            for (int v:words) req.writeInt(v);
            boolean accepted=service.transact(code,req,res,0);
            boolean ok=accepted && (res.dataAvail()<4 || res.readInt()>=0);
            if (!ok) Log.i("Punto","Ink service declined operation "+code);
            return ok;
        } catch (Exception bad) {
            Log.w("Punto","Firmware ink unavailable",bad);
            return false;
        } finally { req.recycle(); res.recycle(); }
    }
    void attach(boolean optIn, int toolbarPx) {
        detach();
        if (!optIn || failed || !isNomad() || toolbarPx<=0) return;
        try {
            java.lang.reflect.Method getter = Class.forName("android.os.ServiceManager")
                    .getMethod("getService",String.class);
            for(String name:new String[]{"service_myservice","service.myservice"}) {
                IBinder candidate=(IBinder)getter.invoke(null,name);
                if (candidate==null) continue;
                String descriptor=candidate.getInterfaceDescriptor();
                // The Nomad A6 X2 on Android 11 lists its native pen service
                // with an empty descriptor. Only allow that exact device/service.
                boolean legacy=Build.MODEL.equalsIgnoreCase("Supernote Nomad")
                    && Build.VERSION.SDK_INT==30 && name.equals("service_myservice")
                    && (descriptor==null || descriptor.isEmpty());
                if (legacy || PROTOCOL.equals(descriptor)) {
                    service=candidate; break;
                }
            }
            if (!call(0,0,0)) { failed=true; service=null; Log.i("Punto","No pen service claim");return; }
            focused=true;
            automatic(true);
            if (!call(1,0) || !call(2,10,200,0)) { failed=true; detach(); return; }
            setPen(allowed);
            if (focused) Log.i("Punto","Firmware ink transactions accepted");
        } catch (Exception unavailable) {
            failed=true; detach();
            Log.i("Punto","Using Android ink: "+unavailable.getClass().getSimpleName());
        }
    }
    private static final int WRITABLE=18888, MUTED=19999;
    private boolean exclude(int width,int height){
        return call(1,1,0,0,width,height,0);
    }
    void setPen(boolean pen) {
        allowed=pen;
        if(!focused || (enabled==pen && configured)) return;
        // The firmware distinguishes the writable-mode command from a
        // regular exclusion rectangle. Reassert it after every pen claim.
        int mode=pen?WRITABLE:MUTED;
        boolean ok=exclude(mode,mode);
        if (!ok) { failed=true; detach(); return; }
        enabled=pen; configured=true;
    }
    private boolean configured;
    void clear() { if(focused) call(6,255,0); }
    interface Region { boolean exclude(int width,int height); }
    static void handoff(Region region,int width,int height,boolean erasing){
        // A regular exclusion masks the canvas until the keyboard sets its own
        // region. The global eraser mute would also silence live keyboard ink.
        if(width<=0||height<=0||!region.exclude(width,height)){
            region.exclude(MUTED,MUTED);
            return;
        }
        if(erasing)region.exclude(WRITABLE,WRITABLE);
    }
    void detach() {
        if(focused) {
            clear();
            android.util.DisplayMetrics display=context.getResources().getDisplayMetrics();
            handoff(this::exclude,display.widthPixels,display.heightPixels,configured&&!enabled);
            automatic(false);
        }
        service=null; configured=focused=enabled=false;
    }
}
