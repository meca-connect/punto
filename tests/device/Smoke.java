package mx.punto;

import android.util.Log;
import android.view.MotionEvent;
import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.widget.GridView;
import android.view.View;
import android.view.ViewGroup;
import static android.view.MotionEvent.*;

/** Only compiled into a disposable test package. Sends synthetic events to its own view. */
final class Smoke {
    private final Notebook.Sheet s;
    private long time=1000;
    Smoke(Notebook.Sheet s){this.s=s;}
    void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    void event(int action,int type,float... xy){
        int n=xy.length/2;
        PointerCoords[] c=new PointerCoords[n];
        PointerProperties[] p=new PointerProperties[n];
        for(int i=0;i<n;i++){
            c[i]=new PointerCoords();c[i].x=xy[2*i]*s.scale;c[i].y=xy[2*i+1]*s.scale;
            c[i].pressure=0.5f;p[i]=new PointerProperties();p[i].id=i;p[i].toolType=type;
        }
        time+=35;
        MotionEvent e=MotionEvent.obtain(1000,time,action,n,p,c,0,0,1,1,0,0,0,0);
        if(action==ACTION_HOVER_ENTER||action==ACTION_HOVER_EXIT)s.onHoverEvent(e);
        else s.onTouchEvent(e);
        e.recycle();
    }
    void rub(boolean lift){
        event(ACTION_DOWN,1,100,200);
        event(ACTION_MOVE,1,180,200);
        event(ACTION_MOVE,1,100,200);
        event(ACTION_MOVE,1,180,200);
        if(lift)event(ACTION_UP,1,180,200);
    }
    GridView grid(View v){
        if(v instanceof GridView)return (GridView)v;
        if(v instanceof ViewGroup){
            ViewGroup p=(ViewGroup)v;
            for(int i=0;i<p.getChildCount();i++){GridView g=grid(p.getChildAt(i));if(g!=null)return g;}
        }
        return null;
    }
    boolean typingTested;
    void afterEditor(int retries,Runnable task){
        after(100,()->{
            if(s.typing.editor==null&&s.hasWindowFocus()){task.run();return;}
            check(retries>0,"keyboard dialog did not close");
            afterEditor(retries-1,task);
        });
    }
    void testHandoff(){
        StringBuilder calls=new StringBuilder();
        WetInk.Region area=(w,h)->{calls.append(w).append('x').append(h).append(' ');return true;};
        WetInk.handoff(area,1404,1872,false);
        check(calls.toString().equals("1404x1872 "),"pen leaves keyboard writable");
        calls.setLength(0);
        WetInk.handoff(area,1872,1404,true);
        check(calls.toString().equals("1872x1404 18888x18888 "),"mask screen before releasing eraser mute");
        calls.setLength(0);
        WetInk.handoff((w,h)->{area.exclude(w,h);return false;},1404,1872,true);
        check(calls.toString().equals("1404x1872 19999x19999 "),"failed exclusion stays muted");
        Log.i("PuntoCheck","Checked keyboard handoff from pen and eraser");
    }
    void commitFromKeyboard(String value,int retries,Runnable next){
        after(100,()->{
            if(!s.typing.field.hasWindowFocus()){
                check(retries>0,"editor did not take focus");
                commitFromKeyboard(value,retries-1,next);return;
            }
            check(!s.wet.available()&&!s.wet.painting(),"canvas released firmware ink");
            s.typing.field.selectAll();
            android.view.inputmethod.InputConnection input=s.typing.field.onCreateInputConnection(
                new android.view.inputmethod.EditorInfo());
            check(input!=null&&input.commitText(value,1),"keyboard commit");
            s.typing.editor.getButton(-1).performClick();
            afterEditor(25,next);
        });
    }
    void testTyping(){
        testHandoff();
        s.fast=true;s.activate();
        boolean nativeInk=s.wet.painting();
        event(ACTION_DOWN,1,216,486);event(ACTION_UP,1,216,486);
        event(ACTION_DOWN,1,216,486);event(ACTION_UP,1,216,486);
        check(s.typing.editor!=null,"double tap text");
        commitFromKeyboard("Title: Árbol de ideas",25,()->{
            check(!nativeInk||s.wet.painting(),"pen restored on editor close");
            check(s.nameOf(1).equals("Árbol de ideas")&&s.feed().markdown(1).contains("Árbol de ideas")&&s.page.cursor==1,"typed Markdown");
            s.toolTap(Paper.RUBBER,false);
            event(ACTION_DOWN,1,236,500);event(ACTION_UP,1,236,500);
            check(s.typing.editor!=null,"tap text");
            commitFromKeyboard("New text",25,()->{
                check(s.eraser&&!s.wet.painting(),"eraser restored on editor close");
                s.toolTap(Paper.PEN,false);
                check(!nativeInk||s.wet.painting(),"return to pen");
                s.fast=false;s.activate();
                check(s.page.cursor==2&&!s.page.shown(0),"replace text");
                s.toolTap(Paper.UNDO,false);check(s.feed().markdown(1).contains("Árbol"),"undo typing");
                s.toolTap(Paper.UNDO,false);check(!s.feed().markdown(1).contains("Árbol"),"remove typing");
                check(s.typing.key(new android.view.KeyEvent(0,android.view.KeyEvent.KEYCODE_G)),
                    "keyboard start, tracking="+s.tracking+" live="+(s.live!=null));
                check(s.typing.field.getText().toString().equals("g"),"keyboard first letter");
                s.typing.editor.dismiss();typingTested=true;
                afterEditor(25,()->run(1));
            });
        });
    }
    void press(GridView grid,int position,boolean cross,int action,long start){
        View card=grid.getChildAt(position);
        check(card!=null&&card.getWidth()>0,"visible card");
        float x=card.getLeft()+(cross?card.getWidth()-52*s.barScale:card.getWidth()/2f);
        float y=card.getTop()+(cross?card.getHeight()-46*s.barScale:card.getHeight()/2f);
        MotionEvent e=MotionEvent.obtain(start,android.os.SystemClock.uptimeMillis(),action,x,y,0);
        grid.dispatchTouchEvent(e);e.recycle();
    }
    void tap(GridView grid,int i,boolean cross){
        long start=android.os.SystemClock.uptimeMillis();
        press(grid,i,cross,ACTION_DOWN,start);press(grid,i,cross,ACTION_UP,start);
    }
    void after(long delay,Runnable job){
        s.postDelayed(()->{
            try{job.run();}catch(Throwable e){Log.e("PuntoCheck","FAIL card gestures",e);}
        },delay);
    }
    boolean restored;
    void archiveGestures(Library archive,GridView list){
        after(340,()->{
            tap(list,0,false);
            check(s.trashed(1)&&archive.isShowing(),"tap must not restore");
            tap(list,0,true);
            check(archive.confirmation!=null&&archive.confirmation.isShowing(),"archive cross shows confirmation");
            archive.confirmation.cancel();
            after(250,()->holdRestoredCard(archive,list,20));
        });
    }
    void holdRestoredCard(Library archive,GridView list,int retries){
        if(!list.hasWindowFocus()||list.isLayoutRequested()){
            check(retries>0,"archive focus after cancelling deletion");
            after(100,()->holdRestoredCard(archive,list,retries-1));return;
        }
        check(s.trashed(1)&&!s.deleted(1),"cancel preserves archive");
        long start=android.os.SystemClock.uptimeMillis();
        press(list,0,false,ACTION_DOWN,start);
        after(750,()->{
            check(!archive.isShowing()&&s.current==1&&!s.trashed(1),"hold restores");
            restored=true;run(2);
        });
    }
    void deleteGestures(){
        s.feed().close();
        s.switchTo(0);
        final int victim=s.current;
        Library gallery=new Library(s.getContext(),s);gallery.show();
        after(360,()->{
            GridView list=grid(gallery.getWindow().getDecorView());
            long start=android.os.SystemClock.uptimeMillis();
            press(list,1,false,ACTION_DOWN,start);
            after(740,()->{
                check(gallery.confirmation!=null&&gallery.confirmation.isShowing(),"hold active scroll");
                gallery.confirmation.getButton(-1).performClick();
                after(550,()->{
                    check(s.deleted(victim)&&!s.disk.path(victim).exists()&&
                        !s.disk.markdownPath(victim).exists()&&s.current!=victim,"active delete");
                    gallery.dismiss();
                    s.switchTo(0);
                    int archived=s.current;s.moveToTrash(archived);
                    Library archive=new Library(s.getContext(),s,true);archive.show();
                    after(350,()->{
                        GridView archivedList=grid(archive.getWindow().getDecorView());
                        check(archivedList.getItemIdAtPosition(0)==archived,"archive target");
                        tap(archivedList,0,true);
                        archive.confirmation.getButton(-1).performClick();
                        after(650,()->{
                            check(s.deleted(archived)&&!s.disk.path(archived).exists()&&
                                !s.disk.markdownPath(archived).exists()&&s.current!=archived,"archive delete");
                            check(grid(archive.getWindow().getDecorView())==null,"archive refreshed");
                            archive.dismiss();Log.i("PuntoCheck","PASS 5 · active hold, archive cross, permanent delete");
                        });
                    });
                });
            });
        });
    }
    // Repeat in the same disposable activity. Timings cover CPU work, not panel latency.
    void performance(){
        Ink.Page page=new Ink.Page();
        s.camera.set(0,0,1);
        for(int i=0;i<10000;i++){
            Ink p=new Ink(false,s.camera);
            for(int j=0;j<20;j++)
                p.input(60+(i%32)*40+j*1.4f,50+(i/32)*60+(j%7)*3,0.5f,false);
            page.commit(p);
        }
        s.page=page;
        s.redraw();
        Bitmap reference=s.ink.copy(Bitmap.Config.ARGB_8888,false);
        long[] replay=new long[7],damage=new long[7],sweep=new long[7];
        for(int run=-2;run<replay.length;run++){
            long start=System.nanoTime();
            s.redraw();
            long draw=System.nanoTime();
            for(int i=0;i<12;i++){
                s.addDamage(page.strokes.get(32*i+i));s.repaintDamage();
            }
            long clips=System.nanoTime();
            page.prepareErase(s.camera,1748);
            Ink pass=Ink.erase();
            for(int i=0;i<120;i++)page.eraseNearby(pass,s.camera,i*10,55,i*10+10,55,19);
            long end=System.nanoTime();
            if(run>=0){
                replay[run]=draw-start;damage[run]=clips-draw;sweep[run]=end-clips;
            }
            check(pass.targets.cardinality()>25,"benchmark stroke hits");
            check(s.ink.sameAs(reference),"clipped replay changed pixels");
            page.rebuild();
        }
        reference.recycle();
        java.util.Arrays.sort(replay);java.util.Arrays.sort(damage);java.util.Arrays.sort(sweep);
        Log.i("PuntoCheck","PASS 7 median us: redraw="+replay[3]/1000+
            " damage12="+damage[3]/1000+" erase120="+sweep[3]/1000);
    }
    void run(int phase){
        try{
            check(s.getContext().getPackageName().startsWith("mx.punto.probe"),"wrong package");
            check(s.ink!=null && !s.readError,"startup");
            if(phase==7){performance();return;}
            if(phase==6){new BarSmoke(s).run();return;}
            if(phase==5){deleteGestures();return;}
            if(phase==4){new PanelSmoke(s).start();return;}
            if(phase==1){
                check(s.camera.left==0 && s.camera.top==0,"new note origin");
                check(s.page.limit(1748)==0&&s.titleBox.enabled,"blank pinned");
                Ink.Page title=new Ink.Page();
                Ink word=new Ink(false);word.input(130,145,.5f,true);title.commit(word);
                check(new ActionPages(title,true).titleInk&&!new ActionPages(title,false).titleInk,"title box crop");
                if(!typingTested){testTyping();return;}
                Ink deep=new Ink(false);deep.input(300,1940,.5f,true);
                s.page.commit(deep);s.changed();s.redraw();
                float h=s.art.visibleHeight;
                s.margins.layout(s.page,s.camera,h);
                check(!s.margins.begin(48,h/2,h)&&s.margins.begin(48,h-76,h)&&s.margins.bubble(),"bottom left only");
                s.margins.cancel();
                event(ACTION_DOWN,1,1382,h-48);event(ACTION_UP,1,1382,h-48);
                check(s.camera.top==h/2,"half screen rail");s.goToStart();
                check(s.page.endX==0,"single strip");
                for(int i=0;i<8;i++){
                    event(ACTION_DOWN,1,1200,600);
                    event(ACTION_POINTER_DOWN|256,1,1200,600,1200,800);
                    event(ACTION_MOVE,1,100,600,100,800);
                    event(ACTION_POINTER_UP|256,1,100,600,100,800);
                    event(ACTION_UP,1,100,600);
                }
                check(s.camera.left==0 && s.camera.top==0 && !s.moving,"sideways swipes ignored");
                event(ACTION_DOWN,1,1200,600);
                event(ACTION_POINTER_DOWN|256,1,1200,600,1200,800);
                event(ACTION_MOVE,1,100,450,100,650);
                check(s.moving&&s.preview.left==0&&s.preview.top==150,"diagonal preview stays vertical");
                event(ACTION_POINTER_UP|256,1,100,450,100,650);
                event(ACTION_UP,1,100,450);
                check(s.camera.left==0&&s.camera.top==150,"diagonal release stays vertical");
                s.goToStart();
                check(s.camera.top==0 && s.camera.left==0,"back to start");
                // Simulate an older note with strokes outside the new bounds.
                s.camera.set(-420,900,1);
                event(ACTION_DOWN,2,60,200);
                event(ACTION_MOVE,2,150,200);
                check(s.ink.getPixel((int)(110*s.scale),(int)(200*s.scale))!=0,"live ink");
                event(ACTION_UP,2,230,200);
                rub(true);check(s.page.shown(1),"post pen guard");
                event(ACTION_HOVER_ENTER,2,100,100);time+=500;
                rub(true);check(s.page.shown(1),"hover guard");
                event(ACTION_HOVER_EXIT,2,100,100);time+=500;
                rub(false);check(!s.page.shown(1),"rub");
                event(ACTION_POINTER_DOWN|256,1,180,200,400,200);
                check(s.page.shown(1),"second finger rollback");
                event(ACTION_MOVE,1,185,100,405,100);
                check(s.moving && s.preview.top>s.camera.top,"scroll travel");
                Bitmap screen=Bitmap.createBitmap(s.getWidth(),s.getHeight(),Bitmap.Config.ARGB_8888);
                Canvas output=new Canvas(screen);
                s.onDraw(output);
                int mx=(int)((Paper.W-24)*s.scale),my=(int)(s.art.visibleHeight*.8*s.scale);
                check((screen.getPixel(mx,my)&255)<90,"right thumb during movement");
                event(ACTION_POINTER_UP|256,1,185,100,405,100);
                event(ACTION_UP,1,185,100);
                s.onDraw(output);
                check(!s.moving && (screen.getPixel(mx,my)&255)<90,"right thumb after release");
                screen.recycle();
                check(s.camera.left==-420 && s.camera.top==1000 && s.camera.zoom==1,"pan");
                s.camera.top-=100;
                for(int i=0;i<20;i++){
                    rub(true);check(!s.page.shown(1) && s.page.cursor==3,"erase group");
                    s.toolTap(Paper.UNDO,false);check(s.page.shown(1),"undo rub");
                }
                s.prefs.edit().putBoolean("fingerErase",false).apply();
                rub(true);check(s.page.shown(1),"erase disabled");
                event(ACTION_DOWN,2,60,500);event(ACTION_UP,2,250,500);
                s.moveToTrash(1);
                check(s.current==2 && s.trashed(1) && s.camera.top==0,"delete last note");
            }else if(phase==2&&!restored){
                check(s.current==2 && s.trashed(1) && s.total==2,"restart");
                Library notes=new Library(s.getContext(),s);notes.show();
                GridView list=grid(notes.getWindow().getDecorView());
                check(list.getCount()==2 && list.getItemIdAtPosition(1)==2,"gallery filter");
                notes.dismiss();
                Library trash=new Library(s.getContext(),s,true);trash.show();
                list=grid(trash.getWindow().getDecorView());
                check(list.getCount()==1 && list.getItemIdAtPosition(0)==1,"trash filter");
                archiveGestures(trash,list);return;
            }
            if(phase!=1){
                check(s.current==1 && !s.trashed(1) && s.page.cursor==3 && s.page.shown(1),"restore");
                check(s.camera.left==-420 && s.camera.top==900,"saved viewport");
                check(!s.prefs.getBoolean("fingerErase",true),"preference");
            }
            s.flush();
            if(phase==3){
                Ink.Page fixture=new Ink.Page();
                for(int i=0;i<10000;i++){
                    Ink p=new Ink(false,s.camera);
                    for(int j=0;j<20;j++)
                        p.input(60+(i%32)*40+j*1.4f,50+(i/32)*60+(j%7)*3,0.5f,false);
                    fixture.commit(p);
                }
                s.page=fixture;
                s.redraw();
                long start=android.os.SystemClock.uptimeMillis();
                for(int i=0;i<120;i++)s.margins.layout(fixture,s.camera,1748);
                Log.i("PuntoCheck","10k strokes, 120 rail layouts ms "+(android.os.SystemClock.uptimeMillis()-start));
                start=android.os.SystemClock.uptimeMillis();
                fixture.prepareErase(s.camera,1748);
                Ink pass=Ink.erase();
                for(int i=0;i<120;i++)fixture.eraseNearby(pass,s.camera,i*10,55,i*10+10,55,19);
                check(pass.targets.cardinality()>25,"dense hit test");
                Log.i("PuntoCheck","10k strokes, prepare and 120 eraser segments ms "+
                        (android.os.SystemClock.uptimeMillis()-start));
            }
            s.postDelayed(()->Log.i("PuntoCheck",s.disk.error?"FAIL save":"PASS "+phase),900);
        }catch(Throwable err){Log.e("PuntoCheck","FAIL "+phase,err);}
    }
}
