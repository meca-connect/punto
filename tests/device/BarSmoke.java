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
        sheet.getLocationOnScreen(a);bar.getLocationOnScreen(b);
        if(bar.getHeight()!=height||bar.getWidth()!=sheet.getWidth()||a[0]!=b[0]||a[1]!=b[1])
            throw new AssertionError(label+" "+bar.getWidth()+"×"+bar.getHeight()+" y="+b[1]+
                " vs "+sheet.getWidth()+"×"+height+" y="+a[1]);
        Bitmap actual=Bitmap.createBitmap(bar.getWidth(),height,Bitmap.Config.ARGB_8888);
        bar.draw(new Canvas(actual));
        int end=Math.round(sheet.barOffset+198*sheet.barScale);
        for(int y=0;y<height;y++)for(int x=0;x<actual.getWidth();x++){
            if(x>=end&&y<height-4)continue;
            if(actual.getPixel(x,y)!=sheet.toolbar.getPixel(x,y))
                throw new AssertionError(label+" logo or rule changed at "+x+","+y);
        }
        actual.recycle();
        for(int angle:new int[]{90,180,270,0}){
            owner.orientation.onOrientationChanged((360-angle)%360);
            for(int i=0;i<bar.getChildCount();i++){
                View child=bar.getChildAt(i);
                if(child.getRotation()!=(child instanceof PanelIcon?angle:0))
                    throw new AssertionError(label+" icon rotation "+angle);
            }
        }
    }
    void turns(){
        owner.orientation.disable();
        owner.orientation.onOrientationChanged(0);
        Bitmap original=sheet.toolbar.copy(Bitmap.Config.ARGB_8888,false);
        int ink=sheet.ink.getGenerationId(),paper=sheet.paper.getGenerationId();
        double top=sheet.camera.top;
        Smoke touch=new Smoke(sheet);
        for(int angle:new int[]{90,180,270,0}){
            owner.orientation.onOrientationChanged((360-angle)%360);
            owner.orientation.onOrientationChanged(-1);
            owner.orientation.onOrientationChanged(45);
            if(sheet.art.iconAngle!=angle||sheet.getWidth()>sheet.getHeight()||sheet.barPx!=height||
                sheet.ink.getGenerationId()!=ink||sheet.paper.getGenerationId()!=paper||sheet.camera.top!=top)
                throw new AssertionError("canvas shifted "+angle);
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
                touch.event(MotionEvent.ACTION_DOWN,MotionEvent.TOOL_TYPE_STYLUS,X[tool],-MID);
                touch.event(MotionEvent.ACTION_UP,MotionEvent.TOOL_TYPE_STYLUS,X[tool],-MID);
                if(sheet.eraser!=(tool==RUBBER))throw new AssertionError("tool tap "+angle);
            }
        }
        original.recycle();
    }
    void run(){
        if(!owner.orientation.canDetectOrientation())throw new AssertionError("sensor unavailable");
        turns();
        owner.orientation.onOrientationChanged(90);
        Library library=new Library(owner,sheet);library.show();
        after(300,()->{
            verify(library,"Scrolls");library.display(true);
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
                                    if(!sheet.bars.isEmpty())throw new AssertionError("detached header");
                                    Log.i("PuntoCheck","PASS 6 · fixed bars, pen pixels, taps and all four rotations");
                                });
                            });
                        });
                    });
                });
            });
        });
    }
}
