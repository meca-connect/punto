package mx.punto;

import android.app.Dialog;
import static mx.punto.Paper.*;
import android.graphics.*;
import android.util.Log;
import android.view.*;

/** Compare the rendered bars of real dialog windows with the writing toolbar. */
final class BarSmoke {
    final Notebook.Sheet sheet;
    final Notebook owner;
    final int height;
    BarSmoke(Notebook.Sheet sheet){
        this.sheet=sheet;
        owner=(Notebook)sheet.getContext();
        height=sheet.barPx;
    }
    void after(int millis,Runnable work){
        sheet.postDelayed(()->{
            try{work.run();}catch(Throwable t){Log.e("PuntoCheck","FAIL header",t);}
        },millis);
    }
    PanelBar find(View v){
        if(v instanceof PanelBar)return (PanelBar)v;
        if(v instanceof ViewGroup){
            ViewGroup g=(ViewGroup)v;
            for(int i=0;i<g.getChildCount();i++){
                PanelBar b=find(g.getChildAt(i));
                if(b!=null)return b;
            }
        }
        return null;
    }
    void verify(Dialog dialog,String label){
        PanelBar bar=find(dialog.getWindow().getDecorView());
        int[] a=new int[2],b=new int[2];
        sheet.fixedBar.getLocationOnScreen(a);bar.getLocationOnScreen(b);
        if(bar.getHeight()!=height||bar.getWidth()!=sheet.fixedBar.getWidth()||a[0]!=b[0]||a[1]!=b[1])
            throw new AssertionError(label+" "+bar.getWidth()+"×"+bar.getHeight()+" y="+b[1]+
                " vs "+sheet.fixedBar.getWidth()+"×"+height+" y="+a[1]);
        Bitmap actual=Bitmap.createBitmap(bar.getWidth(),height,Bitmap.Config.ARGB_8888);
        bar.draw(new Canvas(actual));
        Bitmap expected=Bitmap.createBitmap(bar.getWidth(),height,Bitmap.Config.ARGB_8888);
        sheet.fixedBar.draw(new Canvas(expected));
        if((Color.red(actual.getPixel(5,5))<128)!=sheet.theme.dark)
            throw new AssertionError(label+" wrong theme");
        int end=Math.round(198*sheet.barScale);
        for(int y=0;y<height;y++)for(int x=0;x<actual.getWidth();x++){
            if(x>=end&&y<height-4)continue;
            if(actual.getPixel(x,y)!=expected.getPixel(x,y))
                throw new AssertionError(label+" logo or rule changed at "+x+","+y);
        }
        actual.recycle();expected.recycle();
        for(int angle:new int[]{90,180,270,0}){
            owner.orientation.onOrientationChanged((360-angle)%360);
            for(int i=0;i<bar.getChildCount();i++){
                View child=bar.getChildAt(i);
                if(child.getRotation()!=(child instanceof PanelIcon?angle:0))
                    throw new AssertionError(label+" icon rotation "+angle);
            }
        }
    }
    void stylus(int action,float x,float y){
        MotionEvent.PointerProperties p=new MotionEvent.PointerProperties();
        p.id=0;p.toolType=MotionEvent.TOOL_TYPE_STYLUS;
        MotionEvent.PointerCoords c=new MotionEvent.PointerCoords();
        c.x=x;c.y=y;c.pressure=.7f;
        long now=android.os.SystemClock.uptimeMillis();
        MotionEvent e=MotionEvent.obtain(now,now,action,1,new MotionEvent.PointerProperties[]{p},
            new MotionEvent.PointerCoords[]{c},0,0,1,1,0,0,InputDevice.SOURCE_STYLUS,0);
        owner.dispatchTouchEvent(e);e.recycle();
    }
    void fingers(int angle,int action,int offset){
        int count=action==0||action==1?1:2;
        MotionEvent.PointerProperties[] p=new MotionEvent.PointerProperties[count];
        MotionEvent.PointerCoords[] c=new MotionEvent.PointerCoords[count];
        int w=owner.paperBody.getWidth(),h=owner.paperBody.getHeight();
        for(int i=0;i<count;i++){
            p[i]=new MotionEvent.PointerProperties();p[i].id=i;p[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
            c[i]=new MotionEvent.PointerCoords();
            float x=(600+i*180)*sheet.scale,y=(500+offset)*sheet.scale;
            c[i].x=angle==90?w-y:angle==180?w-x:angle==270?y:x;
            c[i].y=height+(angle==90?x:angle==180?h-y:angle==270?h-x:y);
        }
        long now=android.os.SystemClock.uptimeMillis();
        MotionEvent e=MotionEvent.obtain(now,now,action,count,p,c,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
        owner.dispatchTouchEvent(e);e.recycle();
    }
    void turn(int angle,Bitmap original,double top){
        owner.orientation.onOrientationChanged((360-angle)%360);
        owner.orientation.onOrientationChanged(-1);
        owner.orientation.onOrientationChanged(45);
        after(300,()->{
            TurningBody frame=owner.paperBody;
            int w=frame.getWidth(),h=frame.getHeight();
            boolean side=angle%180!=0;
            if(sheet.art.iconAngle!=angle||frame.content.getRotation()!=angle||sheet.barPx!=height||
                frame.getTop()!=height||sheet.fixedBar.getWidth()!=w||sheet.fixedBar.getTop()!=0||
                sheet.getWidth()!=(side?h:w)||sheet.getHeight()!=(side?w:h)||sheet.camera.top!=top)
                throw new AssertionError("page bounds "+angle+" "+sheet.getWidth()+"x"+sheet.getHeight());
            for(int x=704;x<958;x+=2)for(int y=14;y<height-14;y+=2)
                if(original.getPixel(x,y)!=sheet.toolbar.getPixel(x,y))throw new AssertionError("title rotated");
            int mismatch=0;
            for(int x=-28;x<28;x++)for(int y=-28;y<28;y++){
                int dx=x,dy=y;
                for(int k=0;k<angle;k+=90){int tmp=dx;dx=-dy-1;dy=tmp;}
                if((Color.red(original.getPixel(X[PEN]+x,MID+y))>128)!=
                    (Color.red(sheet.toolbar.getPixel(X[PEN]+dx,MID+dy))>128))mismatch++;
            }
            if(mismatch>38)throw new AssertionError("pen icon "+angle+" mismatch "+mismatch);
            for(int tool:new int[]{RUBBER,PEN}){
                stylus(MotionEvent.ACTION_DOWN,X[tool],MID);
                stylus(MotionEvent.ACTION_UP,X[tool],MID);
                if(sheet.eraser!=(tool==RUBBER))throw new AssertionError("tool tap "+angle);
            }
            // Deliver physical screen coordinates through Android's dispatch pipeline.
            int u=Math.round(424*sheet.scale),v=Math.round(327*sheet.scale);
            int x=angle==90?w-v:angle==180?w-u:angle==270?v:u;
            int y=angle==90?u:angle==180?h-v:angle==270?h-u:v;
            int prior=sheet.page.cursor;
            stylus(MotionEvent.ACTION_DOWN,x,y+height);
            stylus(MotionEvent.ACTION_UP,x,y+height);
            if(sheet.page.cursor!=prior+1)throw new AssertionError("pen down "+angle);
            Ink mark=sheet.page.strokes.get(prior);
            if(Math.abs(Ink.x(mark.at(0))-424)>1||Math.abs(Ink.y(mark.at(0))-327)>1)
                throw new AssertionError("input matrix "+angle);
            Bitmap rendered=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
            frame.draw(new Canvas(rendered));
            if(Color.red(rendered.getPixel(x,y))>120||Color.alpha(rendered.getPixel(x,y))==0)
                throw new AssertionError("ink missed pen "+angle);
            int ink=sheet.ink.getGenerationId(),paper=sheet.paper.getGenerationId();
            sheet.toggleDark();
            frame.draw(new Canvas(rendered));
            if(!sheet.theme.dark||Color.red(rendered.getPixel(x,y))<135||
                Color.red(rendered.getPixel(w/2,h-3))>110||!sheet.prefs.getBoolean("dark",false)||
                ink!=sheet.ink.getGenerationId()||paper!=sheet.paper.getGenerationId())
                throw new AssertionError("dark ink or source bitmap "+angle);
            rendered.recycle();
            sheet.toolTap(UNDO,false);
            fingers(angle,0,0);fingers(angle,5|256,0);fingers(angle,2,75);
            fingers(angle,6|256,75);fingers(angle,1,75);
            if(Math.abs(sheet.camera.top-(top-75))>1)throw new AssertionError("scroll direction "+angle+" "+sheet.camera.top);
            sheet.camera.top=top;sheet.redraw();sheet.remember();
            sheet.toggleDark();
            if(sheet.theme.dark)throw new AssertionError("restore light mode");
            if(angle==0){original.recycle();dialogs();}
            else turn((angle+90)%360,original,top);
        });
    }
    void run(){
        if(!owner.orientation.canDetectOrientation())throw new AssertionError("sensor unavailable");
        for(int lock:new int[]{1,2,3,0}){
            owner.rotationPolicy(false,lock);
            owner.orientation.onOrientationChanged((lock*90+90)%360);
            if(sheet.art.iconAngle!=lock*90||owner.paperBody.content.getRotation()!=lock*90)
                throw new AssertionError("locked rotation "+lock);
        }
        owner.rotationPolicy(true,0);
        stylus(MotionEvent.ACTION_DOWN,X[PEN],MID);
        owner.orientation.onOrientationChanged(270);
        if(sheet.art.iconAngle!=0)throw new AssertionError("turn during contact");
        owner.rotationPolicy(false,0);
        owner.orientation.onOrientationChanged(180);
        stylus(MotionEvent.ACTION_UP,X[PEN],MID);
        if(sheet.art.iconAngle!=0)throw new AssertionError("queued turn survived lock");
        owner.rotationPolicy(true,0);
        Log.i("PuntoCheck","Checked rotation locks and pending sensor events");
        turn(90,sheet.toolbar.copy(Bitmap.Config.ARGB_8888,false),sheet.camera.top);
    }
    void dialogs(){
        owner.orientation.onOrientationChanged(90);
        Library library=new Library(owner,sheet);library.show();
        after(300,()->{
            verify(library,"Scrolls");
            if(!"Dark mode".contentEquals(library.themeButton.getContentDescription()))throw new AssertionError("main moon");
            library.themeButton.performClick();
            if(!sheet.theme.dark||!"Light mode".contentEquals(library.themeButton.getContentDescription()))
                throw new AssertionError("main sun");
            library.display(true);
            after(270,()->{
                verify(library,"Markdown tab");library.dismiss();
                Library archive=new Library(owner,sheet,true);archive.show();
                after(300,()->{
                    verify(archive,"Archive");archive.dismiss();
                    SummaryPanel panel=new SummaryPanel(owner,sheet,new PanelSmoke.Stub());panel.show();
                    after(380,()->{
                        verify(panel,"Summary");panel.archive(false);
                        after(300,()->{
                            verify(panel.preview,"Markdown");panel.preview.dismiss();panel.archive(true);
                            after(300,()->{
                                verify(panel.preview,"History");panel.dismiss();
                                after(180,()->{
                                    if(!sheet.bars.isEmpty()||sheet.bodies.size()!=1)throw new AssertionError("detached header");
                                    sheet.toggleDark();
                                    Log.i("PuntoCheck","PASS 6 · dark mode, fixed bars, rotated scrolls and stylus hits at all four angles");
                                });
                            });
                        });
                    });
                });
            });
        });
    }
}
