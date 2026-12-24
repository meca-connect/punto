package mx.punto;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;

/**
 * Hardware-accelerated views upload a complete modified bitmap even if only a
 * small dirty rect was invalidated. Keep the persistent CPU mask for undo and
 * PNG export, but only upload 256px tiles that changed. Software canvases can
 * clip the CPU mask directly and skip this cache.
 */
final class InkTiles {
    static final int EDGE=256;
    private final Bitmap mask;
    private final int columns,rows;
    private final Bitmap[] images;
    private final boolean[] changed;
    private final Canvas copier=new Canvas();
    private final Paint replace=new Paint();
    InkTiles(Bitmap mask) {
        this.mask=mask;
        columns=(mask.getWidth()+EDGE-1)/EDGE;
        rows=(mask.getHeight()+EDGE-1)/EDGE;
        images=new Bitmap[columns*rows];
        changed=new boolean[images.length];
        replace.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC));
        reset();
    }
    void reset(){java.util.Arrays.fill(changed,true);}
    void dirty(int left,int top,int right,int bottom){
        if(right<=0 || bottom<=0 || top>=mask.getHeight() || left>=mask.getWidth())return;
        int x0=Math.max(0,left)/EDGE, x1=(Math.min(right,mask.getWidth())-1)/EDGE;
        int y0=Math.max(0,top)/EDGE, y1=(Math.min(bottom,mask.getHeight())-1)/EDGE;
        for(int y=y0;y<=y1;y++) for(int x=x0;x<=x1;x++) changed[y*columns+x]=true;
    }
    void draw(Canvas out,Paint display){
        if(!out.isHardwareAccelerated()){out.drawBitmap(mask,0,0,display);return;}
        for(int j=0;j<rows;j++)for(int i=0;i<columns;i++){
            int k=columns*j+i,x=EDGE*i,y=EDGE*j;
            if(changed[k]) {
                if(images[k]==null)images[k]=Bitmap.createBitmap(
                        Math.min(EDGE,mask.getWidth()-x),Math.min(EDGE,mask.getHeight()-y),
                        Bitmap.Config.ARGB_8888);
                copier.setBitmap(images[k]);
                copier.drawBitmap(mask,-x,-y,replace);
                copier.setBitmap(null);
                changed[k]=false;
            }
            out.drawBitmap(images[k],x,y,display);
        }
    }
}
