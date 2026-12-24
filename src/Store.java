package mx.punto;

import android.util.AtomicFile;
import android.util.Log;
import android.os.Handler;
import android.os.Looper;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** Serial writes with per-page coalescing. The UI can reopen pages still in flight. */
final class Store {
    private final File root;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Handler main=new Handler(Looper.getMainLooper());
    private final ConcurrentHashMap<Integer,Ink.Snapshot> pending=new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Integer,String> text=new ConcurrentHashMap<>();
    private final AtomicBoolean busy=new AtomicBoolean();
    private final Runnable onStatus;
    volatile boolean error;
    Store(File root,Runnable onStatus){ this.root=root; this.onStatus=onStatus; }
    File path(int i){return new File(root,"sheet-"+i+".pun");}
    File markdownPath(int i){return new File(root,"sheet-"+i+".md");}
    void markdown(int id,String value){
        text.put(id,value);kick();
    }
    void purge(int id,Runnable done){
        io.execute(()->{
            pending.remove(id);text.remove(id);
            new AtomicFile(path(id)).delete();
            new AtomicFile(markdownPath(id)).delete();
            if(path(id).exists()||markdownPath(id).exists()){error=true;main.post(onStatus);}
            else main.post(done);
        });
    }
    int total(){
        int i=1;
        String[] list=root.list();
        if (list!=null) for (String name:list) {
            if(name.matches("sheet-[0-9]{1,6}\\.pun(\\.bak)?")){
                i=Math.max(i,Integer.parseInt(name.substring(6,name.indexOf('.'))));
            }
        }
        return i;
    }
    Ink.Page open(int num,boolean first) throws IOException {
        Ink.Snapshot s=pending.get(num);
        if(s!=null) {
            Ink.Page p=new Ink.Page(); p.grid=s.grid; p.cursor=s.cursor;
            java.util.Collections.addAll(p.strokes,s.strokes);
            p.markdownRef=markdownPath(num).getName();p.rebuild();
            return p;
        }
        File dest=path(num);
        if(first && !dest.exists() && !new File(dest+".bak").exists()) return new Ink.Page();
        try(FileInputStream f=new AtomicFile(dest).openRead()) {
            return Ink.Snapshot.read(f,f.getChannel().size());
        }
    }
    void save(int id,Ink.Page p) { pending.put(id,p.freeze()); kick(); }
    void kick() {
        if(io.isShutdown() || !busy.compareAndSet(false,true)) return;
        io.execute(()->{
            boolean failed=false;
            try{
                while(!pending.isEmpty()) {
                    Integer id=pending.keys().nextElement();
                    Ink.Snapshot snap=pending.get(id);
                    AtomicFile a=new AtomicFile(path(id));
                    FileOutputStream f=null;
                    try {
                        f=a.startWrite();
                        snap.write(f,markdownPath(id).getName());
                        f.getFD().sync();
                        a.finishWrite(f);
                        pending.remove(id,snap);
                    } catch(IOException | RuntimeException ex) {
                        a.failWrite(f);
                        Log.e("Punto","Page write failed",ex);
                        failed=true; break;
                    }
                }
            } finally {
                boolean wasError=error;
                while(!failed&&!text.isEmpty()){
                    Integer id=text.keys().nextElement();
                    String value=text.get(id);
                    AtomicFile a=new AtomicFile(markdownPath(id));
                    FileOutputStream f=null;
                    try{
                        f=a.startWrite();f.write(value.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                        a.finishWrite(f);text.remove(id,value);
                    }catch(IOException|RuntimeException e){
                        a.failWrite(f);failed=true;Log.e("Punto","Markdown save failed",e);
                    }
                }
                error=failed;
                busy.set(false);
                if(wasError!=failed) main.post(onStatus);
                if(!failed && (!pending.isEmpty()||!text.isEmpty())) main.post(this::kick);
            }
        });
    }
    void close(){ kick(); io.shutdown(); }
}
