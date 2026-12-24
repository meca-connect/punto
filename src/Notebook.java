package mx.punto;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.Toast;
import java.io.*;
import static mx.punto.Paper.*;

public final class Notebook extends Activity {
    private Sheet sheet;
    private SummaryPanel panel;
    ActionFeed actions;
    WifiStatus wifi;
    private Bitmap export;
    private static final int PNG=201;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        wifi=new WifiStatus(this,()->{
            if(sheet!=null){sheet.header();sheet.invalidate(0,0,sheet.getWidth(),sheet.barPx);}
            if(panel!=null)panel.networkChanged();
            if(actions!=null)actions.connectivity();
        });
        sheet=new Sheet();
        actions=new ActionFeed(this,sheet);
        setContentView(sheet);
    }
    @Override protected void onStart(){super.onStart();wifi.start();actions.resume();}
    @Override protected void onStop(){actions.sleep();wifi.stop();super.onStop();}
    @Override public void onWindowFocusChanged(boolean yes) {
        super.onWindowFocusChanged(yes);
        if(sheet==null)return;
        if(yes) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN |
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
            sheet.activate();
        } else sheet.pause();
    }
    @Override protected void onPause(){ if(sheet!=null)sheet.pause(); super.onPause(); }
    @Override protected void onDestroy(){
        if(panel!=null)panel.dismiss();
        if(actions!=null)actions.close();
        if(sheet!=null)sheet.disk.close();
        super.onDestroy();
    }
    private void note(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private void sharePage() {
        if(export!=null)return;
        export=sheet.paper.copy(Bitmap.Config.ARGB_8888,true);
        new Canvas(export).drawBitmap(sheet.ink,0,0,null);
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/png").putExtra(Intent.EXTRA_TITLE,"Punto-"+sheet.current+".png");
        try { startActivityForResult(i,PNG); }
        catch(ActivityNotFoundException unavailable) {export=null;note("No file picker on this device");}
    }
    private String actionExport;
    void exportActions(String title,String markdown){
        actionExport=markdown;
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/markdown").putExtra(Intent.EXTRA_TITLE,title.replaceAll("[\\\\/:*?\"<>|]","_")+".md");
        try{startActivityForResult(i,202);}
        catch(ActivityNotFoundException unavailable){actionExport=null;note("No file picker. Use Copy instead.");}
    }
    @Override protected void onActivityResult(int code,int result,Intent i) {
        super.onActivityResult(code,result,i);
        if(code==202){
            String text=actionExport;actionExport=null;
            if(text==null||result!=RESULT_OK||i==null||i.getData()==null)return;
            new Thread(()->{
                try(OutputStream out=getContentResolver().openOutputStream(i.getData(),"wt")){
                    if(out==null)throw new IOException();
                    out.write(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    runOnUiThread(()->note("Action document saved"));
                }catch(Exception e){runOnUiThread(()->note("Could not save. Use Copy instead."));}
            },"Punto-markdown").start();
            return;
        }
        if(code!=PNG)return;
        Bitmap image=export; export=null;
        if(result!=RESULT_OK || i==null || i.getData()==null)return;
        if(image==null){note("Export interrupted. Try again.");return;}
        new Thread(()->{
            try(OutputStream f=getContentResolver().openOutputStream(i.getData())) {
                if(f==null || !image.compress(Bitmap.CompressFormat.PNG,100,f))throw new IOException();
                runOnUiThread(()->note("Visible area exported"));
            }catch(IOException | RuntimeException e){ runOnUiThread(()->note("Could not export")); }
        },"Punto-export").start();
    }

    final class Sheet extends View {
        final SharedPreferences prefs=getSharedPreferences("notebook",MODE_PRIVATE);
        final AndroidPaper art=new AndroidPaper();
        final WetInk wet=new WetInk(Notebook.this);
        final Store disk;
        final Viewport camera=art.view, preview=new Viewport(), anchor=new Viewport();
        final Rub rub=new Rub();
        boolean moving,rubbing,tracking,two;
        final Scroll scroll=new Scroll();
        final Overview overview=new Overview();
        float eraseX,eraseY;
        long lastPen=-1000;
        boolean hovering;
        final Paint movingGrid=new Paint(Paint.ANTI_ALIAS_FLAG);
        final Matrix patternMatrix=new Matrix();
        final RectF clipBox=new RectF();
        void remember(){
            String key="cam."+current+".";
            prefs.edit().putLong(key+"x",Double.doubleToLongBits(camera.left))
                .putLong(key+"y",Double.doubleToLongBits(camera.top))
                .putFloat(key+"z",camera.zoom).putInt("page",current).apply();
        }
        void position(int id,Ink.Page data,Viewport dest){
            String key="cam."+id+".";
            dest.navigate(data,Double.longBitsToDouble(prefs.getLong(key+"x",0)),
                    Double.longBitsToDouble(prefs.getLong(key+"y",0)));
        }
        void recall(){
            position(current,page,camera);
            art.title=prefs.getString("name."+current,"");
        }
        boolean foundInk;
        void goToStart(){
            foundInk=false;
            camera.navigate(page,0,page.startY);
            wet.clear();remember();redraw();
        }
        void openDocument(){
            if(panel!=null && panel.isShowing())return;
            panel=new SummaryPanel(Notebook.this,this);
            panel.setOnDismissListener(d->panel=null);
            panel.show();
        }
        void findInk(){
            boolean found=foundInk?camera.nextStrip(page,art.visibleHeight):camera.findInk(page,art.visibleHeight);
            if(!found){note("No ink in this note");return;}
            foundInk=true;
            wet.clear();remember();redraw();
        }
        void switchTo(int n){
            if(n==current)return;
            foundInk=false;
            flush();remember();wet.clear();
            if(n==0){
                if(total>=999999)return;
                int grid=page.grid;
                current=++total;page=new Ink.Page();page.grid=grid;
                readError=false;diskSave();recall();
            }else load(n,false);
            overview.changed();eraser=false;wet.setPen(!readError);remember();redraw();
        }
        boolean trashed(int n){return prefs.getBoolean("trash."+n,false);}
        int newest(int skip){
            for(int id=total;id>0;id--)if(id!=skip&&!trashed(id))return id;
            return 0;
        }
        String nameOf(int id){
            String name=prefs.getString("name."+id,"");
            return name.isEmpty()?"Note "+(id<10?"0":"")+id:name;
        }
        void delete(int id){
            new AlertDialog.Builder(Notebook.this).setTitle("Delete “"+nameOf(id)+"”?")
                .setMessage("You can restore it from Notes → Trash.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Move to Trash",(d,w)->moveToTrash(id)).show();
        }
        void moveToTrash(int id){
            flush();
            if(disk.error){disk.kick();note("Save pending. Try again when saved.");return;}
            if(current==id) switchTo(newest(id));
            if(current==id){note("Could not switch notes. Nothing was deleted.");return;}
            prefs.edit().putBoolean("trash."+id,true).apply();
            actions.unsubscribe(id);
            note("Moved to Trash");
        }
        void restoreNote(int id){
            prefs.edit().remove("trash."+id).apply();switchTo(id);
        }
        void rename(int id){
            EditText name=new EditText(Notebook.this);
            name.setSingleLine(true);name.setHint("Note "+id);
            name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(36)});
            name.setText(prefs.getString("name."+id,""));name.selectAll();
            new AlertDialog.Builder(Notebook.this).setTitle("Note name").setView(name)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                    prefs.edit().putString("name."+id,name.getText().toString().trim()).apply();
                    if(id==current){art.title=prefs.getString("name."+id,"");header();invalidate();}
                }).show();
        }
        Ink.Page page;
        Ink live;
        Canvas layer;
        InkTiles tiles;
        Bitmap paper,ink,toolbar;
        int current,total,barPx,penId=-1,button=-1,buttonPointer=-1;
        long pressTime;
        float scale;
        boolean eraser,fast,readError,cleanAfterFrame;
        final Runnable clearOverlay=()->{ if(live==null)wet.clear(); };
        final Runnable save=this::flush;
        final Rect damage=new Rect();
        void diskSave(){disk.save(current,page);}
        Sheet(){
            super(Notebook.this);
            setWillNotDraw(false);
            disk=new Store(getFilesDir(),this::diskStatus);
            total=disk.total();
            current=Math.min(total,Math.max(1,prefs.getInt("page",1)));
            if(trashed(current)){
                current=newest(0);
                if(current==0){
                    current=++total;page=new Ink.Page();diskSave();remember();
                }
            }
            fast=prefs.getBoolean("nativePen",true);
            load(current,true);
        }
        void load(int n,boolean startup) {
            try {
                Ink.Page next=disk.open(n,startup && n==1 && total==1);
                page=next;current=n;readError=false;recall();
                if(startup && !disk.path(current).exists())diskSave();
            } catch(IOException e){
                if(startup){page=new Ink.Page();readError=true;}
                note("Could not read this note. Original kept.");
            }
        }
        void diskStatus(){
            if(disk.error)note("Save failed. Check storage, then tap the note title.");
            header();invalidate();
        }
        void activate(){
            if(barPx==0)return;
            wet.setPen(!eraser && !readError);
            wet.attach(fast,barPx);
        }
        void pause(){
            hovering=false;
            stopGesture(true);
            finish(false);
            flush();button=-1;
            removeCallbacks(clearOverlay);
            wet.detach();
        }
        void flush(){
            if(dirty){removeCallbacks(save);dirty=false;if(!readError)diskSave();}
        }
        boolean dirty;
        void changed(){
            foundInk=false;actions.edited(current);
            overview.changed();saveLater();
        }
        void saveLater(){
            dirty=true;
            removeCallbacks(save);
            postDelayed(save,220);
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            if(w<=0 || h<=0)return;
            finish(false);
            scale=w/(float)W;barPx=Math.round(BAR*scale);
            if(h<=barPx)return;
            paper=Bitmap.createBitmap(w,h-barPx,Bitmap.Config.RGB_565);
            ink=Bitmap.createBitmap(w,h-barPx,Bitmap.Config.ARGB_8888);
            tiles=new InkTiles(ink);
            toolbar=Bitmap.createBitmap(w,barPx,Bitmap.Config.ARGB_8888);
            layer=new Canvas(ink);layer.scale(scale,scale);
            redraw();
            if(hasWindowFocus())activate();
        }
        void header(){
            if(toolbar==null)return;
            art.canvas=new Canvas(toolbar);art.canvas.scale(scale,scale);
            art.bar(page,eraser,current,total,disk.error||readError);
            if(wifi.warning())wifi.draw(art.canvas);
        }
        void pattern(){
            art.canvas=new Canvas(paper);art.canvas.scale(scale,scale);
            art.background(page.grid,paper.getHeight()/scale+1);
            if(page.grid!=Ink.Page.PLAIN){
                Bitmap stamp=Bitmap.createBitmap(STEP,STEP,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(stamp);c.drawColor(Color.WHITE);
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setColor(page.grid==Ink.Page.DOTS?0xffaaaaaa:0xffcccccc);
                if(page.grid==Ink.Page.DOTS)c.drawCircle(42,30,2.2f,p);
                else{p.setStrokeWidth(1.4f);c.drawLine(42,0,42,60,p);c.drawLine(0,30,60,30,p);}
                movingGrid.setShader(new BitmapShader(stamp,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));
            }else movingGrid.setShader(null);
        }
        void redraw(){
            long began=android.os.SystemClock.uptimeMillis();
            art.visibleHeight=ink.getHeight()/scale;
            ink.eraseColor(Color.TRANSPARENT);
            tiles.reset();
            art.canvas=layer;art.render(page,null);pattern();header();invalidate();
            android.util.Log.i("Punto","Viewport redraw ms "+(android.os.SystemClock.uptimeMillis()-began));
        }
        @Override public boolean isOpaque(){return true;}
        @Override protected void onDraw(Canvas c){
            if(ink==null){c.drawColor(Color.WHITE);return;}
            if(!c.quickReject(0,0,getWidth(),barPx,Canvas.EdgeType.AA))
                c.drawBitmap(toolbar,0,0,null);
            if(!c.quickReject(0,barPx,getWidth(),getHeight(),Canvas.EdgeType.AA)){
                if(moving){
                    c.save(); c.clipRect(0,barPx,getWidth(),getHeight());c.translate(0,barPx);
                    if(movingGrid.getShader()==null)c.drawColor(Color.WHITE);
                    else {
                        float z=preview.zoom*scale;
                        patternMatrix.setScale(z,z);
                        patternMatrix.postTranslate((float)(-preview.left%STEP)*z,(float)(-preview.top%STEP)*z);
                        movingGrid.getShader().setLocalMatrix(patternMatrix);
                        c.drawRect(0,0,getWidth(),ink.getHeight(),movingGrid);
                    }
                    c.translate(0,preview.y(camera.top)*scale);
                    tiles.draw(c,0);c.restore();
                    overview.draw(c,preview,barPx,scale);
                } else {
                    c.drawBitmap(paper,0,barPx,null);
                    tiles.draw(c,barPx);
                }
            }
            if(cleanAfterFrame && live==null){
                cleanAfterFrame=false;
                removeCallbacks(clearOverlay);
                postOnAnimation(clearOverlay);
            }
        }
        void restore(Ink area) {
            if(area==null)return;
            if(area.targets!=null){
                for(int i=area.targets.nextSetBit(0);i>=0;i=area.targets.nextSetBit(i+1))
                    addDamage(page.strokes.get(i));
                repaintDamage();return;
            }
            addDamage(area);repaintDamage();
        }
        void addDamage(Ink area){
            clipBox.union(camera.x(area.left()),camera.y(area.top()),camera.x(area.right()),camera.y(area.bottom()));
        }
        void repaintDamage(){
            if(clipBox.isEmpty())return;
            if(!clipBox.intersect(0,0,W,art.visibleHeight)){clipBox.setEmpty();return;}
            layer.save();layer.clipRect(clipBox);
            layer.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);
            art.canvas=layer; art.render(page,null); layer.restore();
            int l=(int)(clipBox.left*scale)-2,t=(int)(clipBox.top*scale)-2;
            int r=(int)(clipBox.right*scale)+2,b=(int)(clipBox.bottom*scale)+2;
            tiles.dirty(l,t,r,b);damage.union(l,t+barPx,r,b+barPx);
            clipBox.setEmpty();
        }
        final Runnable repaintEraser=()->{repaintDamage();publish();};
        void toolTap(int id,boolean longTap) {
            if(id==11){wifi.settings();return;}
            if(id==SUMMARY){flush();openDocument();return;}
            if(id==NOTES){
                if(disk.error)disk.kick();
                else if(longTap && !readError)sharePage();
                else {flush();remember();new Library(Notebook.this,this).show();}
                return;
            }
            if(id==PLUS){switchTo(0);return;}
            if(id==TRASH){delete(current);return;}
            if(readError)return;
            if(id==PEN || id==RUBBER) {
                eraser=id==RUBBER;
                if(longTap && id==PEN){
                    fast=!fast;prefs.edit().putBoolean("nativePen",fast).apply();activate();
                    note(!fast?"Android pen":"Nomad overlay "+(wet.available()?"connected":"unavailable · Android pen"));
                }
                wet.clear(); wet.setPen(!eraser);
            } else if(id==UNDO || id==REDO){
                Ink area=id==UNDO?page.undo():page.redo();
                if(area==null)return;
                restore(area);changed();
            } else if(id>=PLAIN && id<=SQUARE){
                page.grid=id-PLAIN;pattern();saveLater();
            }
            header();invalidate();
        }
        void sweep(float x,float y,float radius) {
            if(page.eraseNearby(live,camera,eraseX,eraseY,x,y,radius)) {
                boolean first=clipBox.isEmpty();
                for(int j=live.targets.nextSetBit(0);j>=0;j=live.targets.nextSetBit(j+1)){
                    if(!restored.get(j)) {addDamage(page.strokes.get(j));restored.set(j);}
                }
                if(first)postOnAnimation(repaintEraser);
            }
            eraseX=x;eraseY=y;
        }
        final java.util.BitSet restored=new java.util.BitSet();
        void startErase(float x,float y){
            live=Ink.erase();restored.clear();eraseX=x;eraseY=y;
            page.prepareErase(camera,art.visibleHeight);
        }
        void sample(float x,float y,float pressure,boolean end){
            if(live==null)return;
            if(live.targets!=null){sweep(x/scale,(y-barPx)/scale,19);return;}
            if(live.input(x/scale,(y-barPx)/scale,pressure,end)){
                int i=live.size-1;
                art.canvas=layer;art.segment(live,i);
                long a=live.at(Math.max(0,i-1)),b=live.at(i);
                int pad=(int)((live.cut?33:3)*scale)+3;
                int ax=(int)(Ink.x(a)*scale), ay=(int)(Ink.y(a)*scale)+barPx;
                int bx=(int)(Ink.x(b)*scale), by=(int)(Ink.y(b)*scale)+barPx;
                tiles.dirty(Math.min(ax,bx)-pad,Math.min(ay,by)-pad-barPx,
                    Math.max(ax,bx)+pad,Math.max(ay,by)+pad-barPx);
                damage.union(Math.min(ax,bx)-pad,Math.min(ay,by)-pad,
                    Math.max(ax,bx)+pad,Math.max(ay,by)+pad);
            }
        }
        void publish(){
            // A single local invalidation for every batch, including Android history.
            // The actual E Ink panel update region is up to the firmware.
            if(!damage.isEmpty()) {
                // Always publish moves. A successful Binder transaction does
                // not ensure the firmware is showing ink on this screen.
                invalidate(damage.left,damage.top,damage.right,damage.bottom);
                damage.setEmpty();
            }
        }
        void finish(boolean cancel){
            if(live==null)return;
            if(live.targets!=null){
                removeCallbacks(repaintEraser);
                if(!cancel)repaintDamage();
            }
            if(cancel){
                if(live.targets!=null)page.rebuild();
                restore(live);
            } else if(live.targets==null || !live.targets.isEmpty()){
                boolean wasUndo=page.cursor>0,wasRedo=page.cursor<page.strokes.size();
                page.commit(live);
                if(!wasUndo || wasRedo){header();damage.union(0,0,getWidth(),barPx);}
                changed();
            }
            penId=-1; live=null;
            wet.setPen(!eraser);
            cleanAfterFrame=true;
            if(damage.isEmpty())postOnAnimation(clearOverlay);
            else publish();
        }
        boolean isPen(MotionEvent e,int i){
            int tool=e.getToolType(i);
            return tool==MotionEvent.TOOL_TYPE_STYLUS || tool==MotionEvent.TOOL_TYPE_ERASER
                || tool==MotionEvent.TOOL_TYPE_MOUSE;
        }
        void stopGesture(boolean cancel) {
            if(rubbing)finish(cancel);
            boolean redraw=moving;
            moving=tracking=rubbing=two=false;rub.armed=false;
            if(redraw){
                if(!cancel){camera.copy(preview);remember();redraw();}
                else invalidate();
            }
        }
        void moveFinger(float x,float y,long when){
            if(rubbing){sweep(x,y,27);publish();return;}
            if(rub.push(x,y,when)){
                moving=false;rubbing=true;
                startErase(rub.xs[0],rub.ys[0]);
                for(int k=1;k<rub.size;k++)sweep(rub.xs[k],rub.ys[k],27);
                invalidate();publish();return;
            }
        }
        @Override public boolean onHoverEvent(MotionEvent e){
            if(!isPen(e,0))return super.onHoverEvent(e);
            hovering=e.getActionMasked()!=MotionEvent.ACTION_HOVER_EXIT;
            lastPen=e.getEventTime();
            if(rubbing)stopGesture(true);
            rub.armed=false;
            return true;
        }
        void touch(MotionEvent e,int action){
            int count=e.getPointerCount();
            if(action==MotionEvent.ACTION_DOWN){
                if(readError)return;
                tracking=true;anchor.copy(camera);preview.copy(camera);
                rub.begin(e.getX()/scale,(e.getY()-barPx)/scale,e.getEventTime());
                if(hovering || e.getEventTime()-lastPen<300 ||
                   !prefs.getBoolean("fingerErase",true))rub.armed=false;
                return;
            }
            if(!tracking)return;
            if(count>2){stopGesture(true);return;}
            if(count==2){
                if(rubbing){finish(true);rubbing=false;}
                float x=e.getX(0)/scale,y=e.getY(0)/scale,u=e.getX(1)/scale,v=e.getY(1)/scale;
                if(!two){
                    rub.armed=false;two=true;scroll.begin(y,v);
                }else if(scroll.move(page,anchor,preview,y,v)){
                    if(!moving && action!=MotionEvent.ACTION_POINTER_UP)
                        overview.begin(page,anchor,art.visibleHeight,
                                (x>W-340 && y<450) || (u>W-340 && v<450));
                    moving=true;postInvalidateOnAnimation();
                }
                if(action==MotionEvent.ACTION_POINTER_UP)stopGesture(false);
                return;
            }
            if(!two && (action==MotionEvent.ACTION_MOVE || action==MotionEvent.ACTION_UP)){
                for(int j=0;j<e.getHistorySize();j++)
                    moveFinger(e.getHistoricalX(j)/scale,(e.getHistoricalY(j)-barPx)/scale,
                            e.getHistoricalEventTime(j));
                moveFinger(e.getX()/scale,(e.getY()-barPx)/scale,e.getEventTime());
            }
            if(action==MotionEvent.ACTION_UP)stopGesture(false);
        }
        int hitTool(float x,float y){
            return wifi.warning() && y>=0 && y<BAR && x>=454 && x<518?11:tool(x,y);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if(ink==null)return true;
            int a=e.getActionMasked(),i=e.getActionIndex();
            boolean down=a==MotionEvent.ACTION_DOWN || a==MotionEvent.ACTION_POINTER_DOWN;
            boolean up=a==MotionEvent.ACTION_UP || a==MotionEvent.ACTION_POINTER_UP;
            if(a==MotionEvent.ACTION_CANCEL){
                button=-1;stopGesture(true);finish(true);
                wet.setPen(!eraser && !readError);return true;
            }
            if(a==MotionEvent.ACTION_DOWN){
                stopGesture(true);if(live!=null)finish(false);button=-1;
            }
            if(penId>=0){
                int j=e.findPointerIndex(penId);
                if(j<0){finish(false);return true;}
                if(a==MotionEvent.ACTION_MOVE || (up && e.getPointerId(i)==penId)){
                    for(int k=0;k<e.getHistorySize();k++)
                        sample(e.getHistoricalX(j,k),e.getHistoricalY(j,k),e.getHistoricalPressure(j,k),false);
                    sample(e.getX(j),e.getY(j),e.getPressure(j),up);
                    if(up){lastPen=e.getEventTime();finish(false);}
                    else publish();
                }
                return true;
            }
            boolean pen=isPen(e,i);
            if(down && pen){hovering=false;lastPen=e.getEventTime();button=-1;stopGesture(true);}
            if(down && e.getY(i)<barPx && !tracking && (pen || e.getPointerCount()==1)){
                button=hitTool(e.getX(i)/scale,e.getY(i)/scale);
                buttonPointer=e.getPointerId(i);pressTime=e.getEventTime();return true;
            }
            if(button>=0){
                if(e.getPointerCount()>1)button=-1;
                else if(up && buttonPointer==e.getPointerId(i)){
                    int pressed=button;button=-1;
                    if(hitTool(e.getX(i)/scale,e.getY(i)/scale)==pressed)
                        toolTap(pressed,e.getEventTime()-pressTime>=650);
                    if(pen)wet.clear();
                }
                return true;
            }
            if(down && pen && !readError && e.getY(i)>=barPx){
                removeCallbacks(clearOverlay);requestUnbufferedDispatch(e);
                boolean cut=eraser || e.getToolType(i)==MotionEvent.TOOL_TYPE_ERASER ||
                        (e.getButtonState() & (MotionEvent.BUTTON_STYLUS_PRIMARY |
                        MotionEvent.BUTTON_STYLUS_SECONDARY | MotionEvent.BUTTON_SECONDARY))!=0;
                wet.setPen(!cut);penId=e.getPointerId(i);
                if(cut)startErase(e.getX(i)/scale,(e.getY(i)-barPx)/scale);
                else live=new Ink(false,camera);
                sample(e.getX(i),e.getY(i),e.getPressure(i),false);publish();
            } else if(!pen)touch(e,a);
            return true;
        }
    }
}
