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
            c[i]=new PointerCoords();c[i].x=xy[2*i]*s.scale;c[i].y=xy[2*i+1]*s.scale+s.barPx;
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
    void testTyping(){
        event(ACTION_DOWN,1,216,486);event(ACTION_UP,1,216,486);
        event(ACTION_DOWN,1,216,486);event(ACTION_UP,1,216,486);
        check(s.typing.editor!=null,"double tap text");
        s.typing.field.setText("Title: Árbol de ideas");
        s.typing.editor.getButton(-1).performClick();
        s.postDelayed(()->{
            check(s.nameOf(1).equals("Árbol de ideas")&&s.feed().markdown(1).contains("Árbol de ideas")&&s.page.cursor==1,"typed Markdown");
            event(ACTION_DOWN,1,236,500);event(ACTION_UP,1,236,500);
            check(s.typing.editor!=null,"tap text");
            s.typing.field.setText("New text");s.typing.editor.getButton(-1).performClick();
            s.postDelayed(()->{
                check(s.page.cursor==2&&!s.page.shown(0),"replace text");
                s.toolTap(Paper.UNDO,false);check(s.feed().markdown(1).contains("Árbol"),"undo typing");
                s.toolTap(Paper.UNDO,false);check(!s.feed().markdown(1).contains("Árbol"),"remove typing");
                check(s.typing.key(new android.view.KeyEvent(0,android.view.KeyEvent.KEYCODE_G))&&
                      s.typing.field.getText().toString().equals("g"),"keyboard first letter");
                s.typing.editor.dismiss();typingTested=true;
                s.postDelayed(()->run(1),240);
            },240);
        },240);
    }
    void run(int phase){
        try{
            check(s.getContext().getPackageName().startsWith("mx.punto.probe"),"wrong package");
            check(s.ink!=null && !s.readError,"startup");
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
                s.overview.begin(s.page,s.camera,1748,false);
                check(s.overview.x(0)==Overview.PAD && s.overview.y(0)==Overview.PAD &&
                    s.page.endX==0 && s.overview.x(Paper.W)<=Overview.WIDTH-Overview.PAD+1,"vertical map frame");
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
                check(s.moving && s.overview.y(s.preview.top)>s.overview.y(s.camera.top),"locator travel");
                Bitmap screen=Bitmap.createBitmap(s.getWidth(),s.getHeight(),Bitmap.Config.ARGB_8888);
                Canvas output=new Canvas(screen);
                s.onDraw(output);
                int mx=(int)((Paper.W-Overview.WIDTH-Overview.GAP+s.overview.x(s.preview.left))*s.scale);
                int my=s.barPx+(int)((Overview.GAP+s.overview.y(s.preview.top+s.art.visibleHeight/2))*s.scale);
                check((screen.getPixel(mx,my)&255)<90,"locator on screen");
                event(ACTION_POINTER_UP|256,1,185,100,405,100);
                event(ACTION_UP,1,185,100);
                s.onDraw(output);
                check(!s.moving && (screen.getPixel(mx,my)&255)>130,"locator hidden after release");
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
            }else if(phase==2){
                check(s.current==2 && s.trashed(1) && s.total==2,"restart");
                Library notes=new Library(s.getContext(),s);notes.show();
                GridView list=grid(notes.getWindow().getDecorView());
                check(list.getCount()==2 && list.getItemIdAtPosition(1)==2,"gallery filter");
                notes.dismiss();
                Library trash=new Library(s.getContext(),s,true);trash.show();
                list=grid(trash.getWindow().getDecorView());
                check(list.getCount()==1 && list.getItemIdAtPosition(0)==1,"trash filter");
                list.performItemClick(null,0,1);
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
                s.overview.changed();
                s.overview.begin(fixture,s.camera,1748,false);
                long built=android.os.SystemClock.uptimeMillis();
                for(int i=0;i<120;i++)s.overview.begin(fixture,s.camera,1748,false);
                Log.i("PuntoCheck","10k strokes, map build ms "+(built-start)+
                        ", 120 cache hits ms "+(android.os.SystemClock.uptimeMillis()-built));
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
