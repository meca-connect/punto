package mx.punto;

import android.graphics.*;
import android.text.*;
import android.text.style.*;
import android.util.Base64;
import android.util.Base64OutputStream;
import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static mx.punto.Paper.W;

/** Replay the original pen layer. Recognition cannot reliably separate a drawing
 * from its handwritten labels. Never turn typed blocks into duplicate images. */
final class Sketch {
    private static final int H=1748;
    private final Ink.Page ink=new Ink.Page();
    private final ArrayList<Band> bands=new ArrayList<>();
    private boolean raster;
    static boolean present(Ink.Page page){
        for(int i=page.cursor-1;i>=0;i--){
            Ink s=page.strokes.get(i);
            if(!s.cut&&s.text==null&&page.shown(i))return true;
        }
        return false;
    }
    Sketch(Ink.Page page){
        TreeMap<Long,List<Ink>> columns=new TreeMap<>();
        for(int i=0;i<page.cursor;i++){
            Ink s=page.strokes.get(i);
            if(!page.shown(i)||s.text!=null)continue;
            ink.strokes.add(s);
            if(s.cut){raster=true;continue;}
            double pad=Ink.PEN_PAD*s.scale;
            long first=(long)Math.floor((s.left()+pad)/W),last=(long)Math.floor((s.right()-pad)/W);
            for(long col=first;col<=Math.max(first,last);col++)
                columns.computeIfAbsent(col,k->new ArrayList<>()).add(s);
        }
        ink.cursor=ink.strokes.size();
        // Trim long blank gaps, leaving paint order intact for legacy raster erasers.
        for(Map.Entry<Long,List<Ink>> column:columns.entrySet()){
            column.getValue().sort(Comparator.comparingDouble(Ink::top));
            Band band=null;
            for(Ink s:column.getValue()){
                double top=Math.floor(s.top())-22,bottom=Math.ceil(s.bottom())+22;
                if(band==null||top>band.bottom+180){
                    band=new Band(column.getKey()* (double)W,top);bands.add(band);
                }
                while(bottom>band.top+H){
                    band.bottom=band.top+H;
                    band=new Band(band.left,band.bottom);bands.add(band);
                }
                band.bottom=Math.max(band.bottom,bottom);
            }
        }
        bands.sort(Comparator.comparingDouble(b->b.top));
    }
    private final class Band {
        final double left,top;
        double bottom;
        Band(double left,double top){this.left=left;this.top=bottom=top;}
        int height(){return (int)(bottom-top);}
        void paint(Canvas c,float scale,ScreenTheme theme){
            int state=c.save();
            c.scale(scale,scale);
            c.clipRect(0,0,W,height());
            if(raster||theme.dark)c.saveLayer(0,0,W,height(),theme.display);
            AndroidPaper art=new AndroidPaper();
            art.view.set(left,top,1);
            art.canvas=c;art.visibleHeight=height();
            art.render(ink,null);
            c.restoreToCount(state);
        }
    }
    static final class Preview extends ReplacementSpan {
        final Band band;
        final int width,height;
        final ScreenTheme theme;
        Preview(Band b,int width,ScreenTheme theme){
            band=b;this.width=width;this.theme=theme;
            height=(int)Math.ceil(b.height()*width/(double)W);
        }
        @Override public int getSize(Paint p,CharSequence text,int start,int end,Paint.FontMetricsInt fm){
            if(fm!=null){fm.ascent=fm.top=-height;fm.descent=fm.bottom=0;}
            return width;
        }
        @Override public void draw(Canvas c,CharSequence text,int start,int end,float x,int top,int y,int bottom,Paint p){
            c.save();c.translate(x,y-height);
            band.paint(c,width/(float)W,theme);
            c.restore();
        }
    }
    void append(SpannableStringBuilder out,int width,ScreenTheme theme){
        if(bands.isEmpty())return;
        if(out.length()>0){
            out.append("\n\n");
            int at=out.length();out.append("Original ink");
            out.setSpan(new StyleSpan(Typeface.BOLD),at,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            out.setSpan(new RelativeSizeSpan(1.25f),at,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        for(Band b:bands){
            if(out.length()>0)out.append('\n');
            out.append('\ufffc');
            out.setSpan(new Preview(b,width,theme),out.length()-1,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
    }
    // Explicit exports only. Stream one cropped PNG at a time without bloating
    // autosaves, clipboard text, Android preferences or the recognition request.
    static void write(OutputStream out,Ink.Snapshot snapshot)throws IOException{
        if(snapshot==null)return;
        Ink.Page page=new Ink.Page();
        Collections.addAll(page.strokes,snapshot.strokes);
        page.cursor=snapshot.cursor;page.rebuild();
        Sketch sketch=new Sketch(page);
        if(sketch.bands.isEmpty())return;
        out.write("\n## Original ink\n".getBytes(UTF_8));
        int index=0;
        for(Band band:sketch.bands){
            Bitmap image=Bitmap.createBitmap(W,band.height(),Bitmap.Config.ARGB_8888);
            try{
                image.eraseColor(Color.WHITE);
                band.paint(new Canvas(image),1,ScreenTheme.LIGHT);
                out.write(("\n![Ink "+(++index)+"](data:image/png;base64,").getBytes(UTF_8));
                try(OutputStream png=new Base64OutputStream(out,Base64.NO_WRAP|Base64.NO_CLOSE)){
                    if(!image.compress(Bitmap.CompressFormat.PNG,100,png))throw new IOException("Ink export failed");
                }
                out.write(")\n".getBytes(UTF_8));
            }finally{image.recycle();}
        }
    }
}
