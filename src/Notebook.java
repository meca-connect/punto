package mx.punto;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.content.*;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.Toast;
import java.io.*;
import static mx.punto.Paper.*;

public final class Notebook extends Activity {
    private Sheet sheet;
    OrientationEventListener orientation;
    private SummaryPanel panel;
    TranscriptStrip strip;
    ActionFeed actions;
    WifiStatus wifi;
    private Bitmap export;
    private static final int PNG=201;
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        wifi=new WifiStatus(this,()->{
            if(sheet!=null){sheet.header();sheet.invalidate(0,0,sheet.getWidth(),sheet.barPx);}
            if(panel!=null)panel.networkChanged();
            if(strip!=null)strip.update();
            if(actions!=null)actions.connectivity();
        });
        sheet=new Sheet();
        orientation=new OrientationEventListener(this,android.hardware.SensorManager.SENSOR_DELAY_UI){
            @Override public void onOrientationChanged(int degrees){
                // Keep the last stable quarter turn while flat or near a diagonal.
                if(degrees==ORIENTATION_UNKNOWN||Math.abs((degrees+45)%90-45)>32)return;
                int turn=(degrees+45)/90;
                sheet.rotateIcons((4-turn)%4*90);
            }
        };
        actions=new ActionFeed(this,sheet);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setMotionEventSplittingEnabled(false);
        root.addView(sheet,new LinearLayout.LayoutParams(-1,0,7));
        strip=new TranscriptStrip(this,sheet);
        root.addView(strip,new LinearLayout.LayoutParams(-1,0,3));
        setContentView(root);
        strip.bind();
        actions.typed(sheet.current,sheet.page);actions.sync(sheet.current);
    }
    @Override public boolean onKeyDown(int code,KeyEvent event){
        if(sheet!=null&&sheet.typing.key(event))return true;
        return super.onKeyDown(code,event);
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
    @Override protected void onResume(){
        super.onResume();
        if(orientation.canDetectOrientation())orientation.enable();
    }
    @Override protected void onPause(){
        orientation.disable();
        if(sheet!=null)sheet.pause();
        super.onPause();
    }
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
            .setType("image/png").putExtra(Intent.EXTRA_TITLE,"Hitch Scroll-"+sheet.current+".png");
        try { startActivityForResult(i,PNG); }
        catch(ActivityNotFoundException unavailable) {export=null;note("No file picker on this device");}
    }
    private Ink.Snapshot exportInk;
    private String exportBody,exportTitle;
    private String safeName(String title){return title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").trim();}
    void saveScroll(boolean pdf){
        if(sheet.readError||exportInk!=null)return;
        sheet.flush();exportInk=sheet.page.freeze();
        exportBody=actions.markdown(sheet.current);exportTitle=safeName(sheet.nameOf(sheet.current));
        while(exportTitle.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>220)
            exportTitle=exportTitle.substring(0,exportTitle.offsetByCodePoints(exportTitle.length(),-1));
        try{
            if(pdf)startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/pdf").putExtra(Intent.EXTRA_TITLE,exportTitle+".pdf"),204);
            else startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),203);
        }
        catch(ActivityNotFoundException e){exportInk=null;exportBody=null;note("No folder picker available");}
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
        if(code==203||code==204){
            final Ink.Snapshot strokes=exportInk;
            final String markdown=exportBody,title=exportTitle;
            exportInk=null;exportBody=null;
            if(strokes==null||result!=RESULT_OK||i==null||i.getData()==null)return;
            new Thread(()->{
                try{
                    if(code==204){
                        android.net.Uri uri=i.getData();
                        try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
                            if(out==null)throw new IOException();
                            ScrollPdf.write(out,title,strokes);
                        }
                        runOnUiThread(()->{
                            Intent send=new Intent(Intent.ACTION_SEND).setType("application/pdf")
                                .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                            send.setClipData(ClipData.newRawUri(title,uri));
                            try{startActivity(Intent.createChooser(send,"Share PDF"));}
                            catch(ActivityNotFoundException|SecurityException unavailable){note("PDF saved");}
                        });
                        return;
                    }
                    String name=ScrollFiles.write(getContentResolver(),i.getData(),title,strokes,markdown);
                    runOnUiThread(()->note("Saved "+name+" · PDF, Markdown and ink"));
                }catch(Exception e){runOnUiThread(()->note("Could not save. Try another folder."));}
            },"Punto-export").start();
            return;
        }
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
        final Margins margins=new Margins();
        final TitleBox titleBox=new TitleBox();
        final Typing typing=new Typing(this);
        boolean titleTap,bodyTap;
        float tapX,tapY;
        void newPage(){
            current=++total;page=new Ink.Page();
            prefs.edit().putBoolean("box."+current,true).putInt("lastId",total).apply();
        }
        float barScale,barOffset;
        ActionFeed feed(){return actions;}
        void details(){
            art.title=nameOf(current);
            titleBox.bind(prefs.getBoolean("box."+current,false),current,
                art.title.equals("Scroll "+(current<10?"0":"")+current)?"":art.title,page);
            if(actions==null)return;
            margins.insights(actions.insightCount(current),actions.unread(current));
            if(toolbar!=null){
                header();invalidate(0,0,getWidth(),barPx+(int)(TitleBox.B*scale));
                int cy=getHeight()-Math.round(76*scale);
                invalidate(0,cy-(int)(60*scale),(int)(110*scale),cy+(int)(60*scale));
            }
        }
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
            details();
        }
        boolean foundInk;
        void goToStart(){
            foundInk=false;
            camera.navigate(page,0,page.startY);
            wet.clear();remember();redraw();
        }
        void openDocument(){openDocument(false);}
        void openDocument(boolean account){
            if(panel!=null && panel.isShowing())return;
            panel=new SummaryPanel(Notebook.this,this);panel.showAccount=account;
            panel.setOnDismissListener(d->{if(panel==d)panel=null;});
            panel.show();
        }
        void findInk(){
            boolean found=foundInk?camera.nextStrip(page,art.visibleHeight):camera.findInk(page,art.visibleHeight);
            if(!found){note("No ink in this scroll");return;}
            foundInk=true;
            wet.clear();remember();redraw();
        }
        void switchTo(int n){
            if(n==current)return;
            foundInk=false;
            flush();remember();wet.clear();
            if(n==0){
                if(total>=999999)return;
                newPage();
                readError=false;diskSave();recall();
            }else load(n,false);
            eraser=false;wet.setPen(!readError);remember();redraw();actions.typed(current,page);actions.sync(current);
            strip.bind();
        }
        boolean deleted(int n){return prefs.getBoolean("deleted."+n,false);}
        boolean trashed(int n){return prefs.getBoolean("trash."+n,false);}
        int newest(int skip){
            for(int id=total;id>0;id--)if(id!=skip&&!deleted(id)&&!trashed(id))return id;
            return 0;
        }
        String nameOf(int id){
            String name=prefs.getString("name."+id,"");
            if(name.isEmpty()&&actions!=null)name=actions.title(id);
            return name.isEmpty()?"Scroll "+(id<10?"0":"")+id:name;
        }
        void archive(int id){
            new AlertDialog.Builder(Notebook.this).setTitle("Archive “"+nameOf(id)+"”?")
                .setMessage("Restore it anytime from Archive.")
                .setNegativeButton("Cancel",null)
                .setPositiveButton("Archive",(d,w)->moveToTrash(id)).show();
        }
        void moveToTrash(int id){
            flush();
            if(disk.error){disk.kick();note("Save pending. Try again when saved.");return;}
            if(current==id) switchTo(newest(id));
            if(current==id){note("Could not switch scrolls. Nothing was deleted.");return;}
            prefs.edit().putBoolean("trash."+id,true).apply();
            actions.unsubscribe(id);
            note("Archived");
        }
        AlertDialog confirmDelete(int id,Runnable refresh,Runnable renameAction){
            boolean archived=trashed(id);
            AlertDialog.Builder dialog=new AlertDialog.Builder(Notebook.this)
                .setTitle("Delete “"+nameOf(id)+"” permanently?")
                .setMessage("Removes handwriting, Markdown and history from Hitch Scroll. Exported copies stay in their folders.")
                .setNegativeButton("Cancel",null).setPositiveButton("Delete",(d,w)->{
                    if(id<=0||id>total||deleted(id)||trashed(id)!=archived)return;
                    flush();
                    if(disk.error){disk.kick();note("Save pending. Try again when saved.");return;}
                    if(id==current)switchTo(newest(id));
                    if(id==current){note("Could not switch scrolls. Nothing was deleted.");return;}
                    prefs.edit().putBoolean("deleted."+id,true).putBoolean("trash."+id,true).putInt("lastId",total)
                        .remove("transcriptStrip."+id).remove("box."+id).remove("name."+id).remove("cam."+id+".x").remove("cam."+id+".y")
                        .remove("cam."+id+".z").apply();
                    actions.purge(id);
                    disk.purge(id,()->note("Scroll deleted"));
                    if(refresh!=null)refresh.run();
                });
            if(renameAction!=null)dialog.setNeutralButton("Rename",(d,w)->renameAction.run());
            return dialog.show();
        }
        void restoreNote(int id){
            if(deleted(id))return;
            prefs.edit().remove("trash."+id).apply();switchTo(id);
        }
        void rename(int id){
            EditText name=new EditText(Notebook.this);
            name.setSingleLine(true);name.setHint("Automatic title");
            name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(80)});
            name.setText(prefs.getString("name."+id,""));name.selectAll();
            new AlertDialog.Builder(Notebook.this).setTitle("Scroll title").setView(name)
                .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                    prefs.edit().putString("name."+id,name.getText().toString().trim()).apply();
                    actions.sync(id);if(id==current){details();invalidate();}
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
        void diskSave(){
            disk.save(current,page);
            if(actions!=null&&!disk.markdownPath(current).exists())actions.sync(current);
        }
        Sheet(){
            super(Notebook.this);
            setWillNotDraw(false);
            art.wordmark=getContext().getDrawable(getResources().getIdentifier("hitch","drawable",getContext().getPackageName()));
            disk=new Store(getFilesDir(),this::diskStatus);
            total=Math.max(disk.total(),prefs.getInt("lastId",1));
            current=Math.min(total,Math.max(1,prefs.getInt("page",1)));
            if(trashed(current)){
                current=newest(0);
                if(current==0){
                    newPage();diskSave();remember();
                }
            }
            fast=prefs.getBoolean("nativePen",true);
            load(current,true);
        }
        void load(int n,boolean startup) {
            try {
                Ink.Page next=disk.open(n,startup && n==1 && total==1);
                page=next;current=n;readError=false;recall();
                if(startup && !disk.path(current).exists()){
                    prefs.edit().putBoolean("box."+current,true).apply();diskSave();
                }
            } catch(IOException e){
                if(startup){page=new Ink.Page();readError=true;}
                note("Could not read this scroll. Original kept.");
            }
        }
        void diskStatus(){
            if(disk.error)note("Save failed. Check storage, then tap the scroll title.");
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
        void changed(){changed(false);}
        void changed(boolean erased){
            foundInk=false;
            if(erased){actions.erased(current,page);if(titleBox.enabled&&titleBox.hasInk)details();}
            if(live==null)actions.typed(current,page);
            actions.edited(current);
            saveLater();
            if(toolbar!=null){
                invalidate(getWidth()-(int)(44*scale),barPx,getWidth(),getHeight());
                if(camera.top>page.limit(art.visibleHeight)){redraw();remember();}
            }
        }
        void saveLater(){
            dirty=true;
            removeCallbacks(save);
            postDelayed(save,220);
        }
        @Override protected void onSizeChanged(int w,int h,int oldW,int oldH) {
            if(w<=0 || h<=0)return;
            stopGesture(true);button=-1;finish(false);
            scale=w/(float)W;
            barScale=scale;
            barOffset=barOrigin(w,barScale);
            barPx=Math.round(BAR*barScale);
            if(h<=barPx)return;
            paper=Bitmap.createBitmap(w,h-barPx,Bitmap.Config.RGB_565);
            ink=Bitmap.createBitmap(w,h-barPx,Bitmap.Config.ARGB_8888);
            tiles=new InkTiles(ink);
            toolbar=Bitmap.createBitmap(w,barPx,Bitmap.Config.ARGB_8888);
            layer=new Canvas(ink);layer.scale(scale,scale);
            details();redraw();
            if(hasWindowFocus())activate();
        }
        final java.util.Set<PanelBar> bars=new java.util.HashSet<>();
        void rotateIcons(int angle){
            if(art.iconAngle==angle)return;
            art.iconAngle=angle;
            header();
            invalidate(0,0,getWidth(),barPx);
            for(PanelBar bar:bars)bar.rotateIcons(angle);
        }
        void header(){
            if(toolbar==null)return;
            art.canvas=new Canvas(toolbar);art.canvas.drawColor(WHITE);
            art.canvas.translate(barOffset,0);art.canvas.scale(barScale,barScale);
            art.bar(page,eraser,current,total,disk.error||readError);
            if(wifi.warning()){
                art.beginIcon(WIFI,MID);
                wifi.draw(art.canvas);
                art.endIcon();
            }
        }
        void pattern(){
            art.canvas=new Canvas(paper);art.canvas.scale(scale,scale);
            art.background(Ink.Page.DOTS,paper.getHeight()/scale);
            if(movingGrid.getShader()==null){
                Bitmap stamp=Bitmap.createBitmap(STEP,STEP,Bitmap.Config.ARGB_8888);
                Canvas c=new Canvas(stamp);c.drawColor(Color.WHITE);
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setColor(0xffaaaaaa);
                c.drawCircle(42,30,2.2f,p);
                movingGrid.setShader(new BitmapShader(stamp,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT));
            }
        }
        void redraw(){
            long began=android.os.SystemClock.uptimeMillis();
            art.visibleHeight=ink.getHeight()/scale;
            camera.set(camera.left,page.clamp(camera.top,art.visibleHeight),1);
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
                    c.restore();titleBox.draw(c,preview,barPx,scale);
                    c.save();c.clipRect(0,barPx,getWidth(),getHeight());c.translate(0,barPx+preview.y(camera.top)*scale);
                    tiles.draw(c,0);c.restore();
                } else {
                    c.drawBitmap(paper,0,barPx,null);
                    titleBox.draw(c,camera,barPx,scale);
                    tiles.draw(c,barPx);
                }
                margins.draw(c,page,moving?preview:camera,barPx,scale,art.visibleHeight);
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
            if(id==TRANSCRIPT){flush();strip.toggle();return;}
            if(id==NOTES){
                if(disk.error)disk.kick();
                else if(longTap && !readError)sharePage();
                else {flush();remember();new Library(Notebook.this,this).show();}
                return;
            }
            if(id==PLUS){switchTo(0);return;}
            if(id==ARCHIVE){if(longTap)confirmDelete(current,null,null);else archive(current);return;}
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
                if(area.text!=null)redraw();else restore(area);
                if(titleBox.enabled&&TitleBox.touches(area))details();
                changed(area.replaces>=0||(id==UNDO?!area.cut:area.cut));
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
            if(art.transcriptVisible&&y>=getHeight()){finish(false);return;}
            if(live.targets!=null){sweep(x/scale,(y-barPx)/scale,19);return;}
            if(live.input(x/scale,(y-barPx)/scale,pressure,end)){
                int i=live.size-1;
                if(titleBox.enabled&&!titleBox.hasInk&&TitleBox.touches(live)){
                    titleBox.hasInk=true;invalidate(0,barPx,getWidth(),barPx+(int)(TitleBox.B*scale));
                }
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
                restore(live);if(titleBox.enabled)details();
            } else if(live.targets==null || !live.targets.isEmpty()){
                boolean wasUndo=page.cursor>0,wasRedo=page.cursor<page.strokes.size();
                page.commit(live);
                if(!wasUndo || wasRedo){header();damage.union(0,0,getWidth(),barPx);}
                changed(live.cut);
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
            moving=tracking=rubbing=two=false;rub.armed=false;margins.cancel();
            if(redraw){
                if(!cancel){camera.copy(preview);settled();}
                else invalidate();
            }
        }
        void settled(){
            remember();redraw();
            if(camera.top>anchor.top)actions.descended(current);
        }
        void moveFinger(float x,float y,long when){
            if(art.transcriptVisible&&y>=art.visibleHeight){stopGesture(false);return;}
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
                tapX=e.getX()/scale;tapY=(e.getY()-barPx)/scale;
                bodyTap=!hovering&&e.getEventTime()-lastPen>=500;
                titleTap=titleBox.enabled&&!hovering&&e.getEventTime()-lastPen>=500&&
                    tapX>=TitleBox.L&&tapX<=TitleBox.R&&tapY+camera.top>=TitleBox.T&&tapY+camera.top<=TitleBox.B;
                margins.layout(page,camera,art.visibleHeight);
                if(!hovering&&e.getEventTime()-lastPen>=500&&
                    margins.begin(e.getX()/scale,(e.getY()-barPx)/scale,art.visibleHeight)){
                    rub.armed=false;return;
                }
                rub.begin(e.getX()/scale,(e.getY()-barPx)/scale,e.getEventTime());
                if(hovering || e.getEventTime()-lastPen<300 ||
                   !prefs.getBoolean("fingerErase",true))rub.armed=false;
                return;
            }
            if(!tracking)return;
            if(count!=1||Math.abs(e.getX()/scale-tapX)>18||Math.abs((e.getY()-barPx)/scale-tapY)>18)titleTap=bodyTap=false;
            if(action==MotionEvent.ACTION_UP&&titleTap&&!two&&!rubbing){
                stopGesture(false);rename(current);return;
            }
            if(count>2){stopGesture(true);return;}
            if(count==2){
                if(margins.dragging){stopGesture(true);return;}
                margins.cancel();
                if(rubbing){finish(true);rubbing=false;}
                float y=e.getY(0)/scale,v=e.getY(1)/scale;
                if(!two){
                    rub.armed=false;two=true;scroll.begin(y,v);
                }else if(scroll.move(page,anchor,preview,art.visibleHeight,y,v)){
                    moving=true;postInvalidateOnAnimation();
                }
                if(action==MotionEvent.ACTION_POINTER_UP)stopGesture(false);
                return;
            }
            if(margins.active()){
                float x=e.getX()/scale,y=(e.getY()-barPx)/scale;
                if(margins.drag(x,y,page,anchor,preview,art.visibleHeight)){
                    moving=true;postInvalidateOnAnimation();
                }
                if(action==MotionEvent.ACTION_UP){
                    boolean tap=margins.active()&&!moving;
                    boolean bubble=margins.bubble();
                    if(tap&&!bubble)margins.step(page,camera,art.visibleHeight);
                    stopGesture(false);
                    if(tap&&bubble){flush();openDocument();}
                    else if(tap){wet.clear();settled();}
                }
                return;
            }
            if(action==MotionEvent.ACTION_UP&&bodyTap&&!two&&!rubbing){
                stopGesture(false);typing.tap(tapX,tapY,e.getEventTime());return;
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
            return wifi.warning() && y>=0 && y<BAR && Math.abs(x-WIFI)<37?11:tool(x,y);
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
                button=hitTool((e.getX(i)-barOffset)/barScale,e.getY(i)/barScale);
                buttonPointer=e.getPointerId(i);pressTime=e.getEventTime();return true;
            }
            if(button>=0){
                if(e.getPointerCount()>1)button=-1;
                else if(up && buttonPointer==e.getPointerId(i)){
                    int pressed=button;button=-1;
                    if(hitTool((e.getX(i)-barOffset)/barScale,e.getY(i)/barScale)==pressed)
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
