package mx.punto;

import android.app.Dialog;
import android.content.pm.ActivityInfo;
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
    }
    void run(boolean landscape){
        owner.setRequestedOrientation(landscape?ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE:
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        after(1200,()->{
            if((sheet.getWidth()>sheet.getHeight())!=landscape||sheet.barPx!=height)
                throw new AssertionError("rotation");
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
                                    if(landscape)run(false);
                                    else Log.i("PuntoCheck","PASS 6 · all headers match canvas in both orientations");
                                });
                            });
                        });
                    });
                });
            });
        });
    }
}
