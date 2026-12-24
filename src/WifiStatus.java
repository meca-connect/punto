package mx.punto;

import android.app.Activity;
import android.content.*;
import android.graphics.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.provider.Settings;
import android.widget.Toast;

final class WifiStatus extends BroadcastReceiver {
    final Activity owner;
    final Runnable changed;
    final ConnectivityManager conn;
    final WifiManager radio;
    private boolean watching;
    private String state="";
    private final ConnectivityManager.NetworkCallback updates=new ConnectivityManager.NetworkCallback(){
        @Override public void onCapabilitiesChanged(Network n,NetworkCapabilities c){owner.runOnUiThread(WifiStatus.this::refresh);}
        @Override public void onLost(Network n){owner.runOnUiThread(WifiStatus.this::refresh);}
    };
    WifiStatus(Activity a,Runnable notify){
        owner=a;changed=notify;
        conn=a.getSystemService(ConnectivityManager.class);
        radio=a.getApplicationContext().getSystemService(WifiManager.class);
    }
    void start(){
        if(watching)return;
        watching=true;
        owner.registerReceiver(this,new IntentFilter(WifiManager.WIFI_STATE_CHANGED_ACTION));
        try{conn.registerDefaultNetworkCallback(updates);}catch(RuntimeException ignored){}
        refresh();
    }
    void stop(){
        if(!watching)return;
        watching=false;owner.unregisterReceiver(this);
        try{conn.unregisterNetworkCallback(updates);}catch(RuntimeException ignored){}
    }
    public void onReceive(Context c,Intent i){refresh();}
    void refresh(){
        if(!watching)return;
        NetworkCapabilities cap=conn.getNetworkCapabilities(conn.getActiveNetwork());
        String next;
        if(radio!=null && !radio.isWifiEnabled())next="Wi-Fi off";
        else if(cap==null)next="Wi-Fi disconnected";
        else if(!cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))next="Internet unverified";
        else next="";
        if(!next.equals(state)){state=next;changed.run();}
    }
    boolean warning(){return !state.isEmpty();}
    String label(){return warning()?state:"Online";}
    boolean offline(){return conn.getActiveNetwork()==null;}
    void settings(){
        try{owner.startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS));}
        catch(ActivityNotFoundException e){Toast.makeText(owner,"Open Wi-Fi in Settings",Toast.LENGTH_SHORT).show();}
    }
    void draw(Canvas c){
        c.save();c.translate(Paper.WIFI-486,0);
        Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStrokeCap(Paint.Cap.ROUND);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(4.5f);p.setColor(Color.BLACK);
        for(int r:new int[]{19,31})c.drawArc(486-r,79-r,486+r,79+r,222,96,false,p);
        p.setStyle(Paint.Style.FILL);c.drawCircle(486,76,4,p);
        p.setColor(Color.WHITE);p.setStrokeWidth(11);c.drawLine(466,41,505,82,p);
        p.setColor(Color.BLACK);p.setStrokeWidth(5);c.drawLine(466,41,505,82,p);
        c.restore();
    }
}
