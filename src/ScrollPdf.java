package mx.punto;

import android.graphics.*;
import android.graphics.pdf.PdfDocument;
import android.text.*;
import java.io.*;
import java.util.*;

/** Fixed portrait sheets for sharing. Keep gaps in old, wide scrolls sparse. */
final class ScrollPdf {
    static final int W=Paper.W,H=1748;
    static void write(OutputStream out,String title,Ink.Snapshot snapshot)throws IOException{
        Ink.Page data=new Ink.Page();
        Collections.addAll(data.strokes,snapshot.strokes);
        data.cursor=snapshot.cursor;data.rebuild();
        TreeMap<Long,TreeSet<Long>> rows=new TreeMap<>();
        boolean raster=false;
        int count=0;
        for(int i=0;i<data.cursor;i++){
            if(!data.shown(i))continue;
            Ink s=data.strokes.get(i);
            if(s.cut){raster=true;continue;}
            double pad=Ink.PEN_PAD*s.scale;
            long l=(long)Math.floor((s.left()+pad)/W),r=(long)Math.floor((s.right()-pad)/W);
            long t=(long)Math.floor((s.top()+pad)/H),b=(long)Math.floor((s.bottom()-pad)/H);
            for(long y=t;y<=Math.max(t,b);y++){
                TreeSet<Long> cols=rows.computeIfAbsent(y,k->new TreeSet<>());
                for(long x=l;x<=Math.max(l,r);x++)if(cols.add(x)&&++count>1000)
                    throw new IOException("Too many PDF sheets");
            }
        }
        if(rows.isEmpty())rows.computeIfAbsent(0L,k->new TreeSet<>()).add(0L);
        TextPaint text=new TextPaint(Paint.ANTI_ALIAS_FLAG);text.setTextSize(16);
        String label=TextUtils.ellipsize(title,text,560,TextUtils.TruncateAt.END).toString();
        AndroidPaper art=new AndroidPaper();
        PdfDocument pdf=new PdfDocument();
        try{
            int number=0;
            for(long row:rows.keySet())for(long col:rows.get(row)){
                PdfDocument.Page page=pdf.startPage(new PdfDocument.PageInfo.Builder(W/2,936,++number).create());
                try{
                    Canvas c=page.getCanvas();c.drawColor(Color.WHITE);
                    c.drawText(label,20,29,text);c.drawText(String.valueOf(number),640,29,text);
                    c.translate(0,44);c.scale(.5f,.5f);c.clipRect(0,0,W,H);
                    art.view.set(col*(double)W,row*(double)H,1);
                    art.canvas=c;art.background(Ink.Page.DOTS,H);
                    if(raster){
                        Bitmap layer=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);
                        try{
                            art.canvas=new Canvas(layer);art.render(data,null);
                            c.drawBitmap(layer,0,0,null);
                        }finally{layer.recycle();}
                    }else art.render(data,null);
                }finally{pdf.finishPage(page);}
            }
            pdf.writeTo(out);
        }finally{pdf.close();}
    }
}
