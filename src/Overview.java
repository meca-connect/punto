package mx.punto;

import android.graphics.*;
import static mx.punto.Paper.*;

/** Temporary locator for two-finger travel. No bitmaps or point work on pen input. */
final class Overview {
    static final int WIDTH=248, HEIGHT=308, GAP=26, PAD=18;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds=new RectF();
    private final Path paths=new Path();
    private final float[] specks=new float[2048];
    private Bitmap map;
    private double ox,oy,unit;
    private float height;
    private int inset;
    private boolean valid;
    void changed(){valid=false;}
    float x(double world){return (float)((world-ox)*unit+PAD);}
    float y(double world){return (float)((world-oy)*unit+PAD);}
    void begin(Ink.Page page,Viewport v,float h,boolean left){
        inset=left?GAP:W-WIDTH-GAP;
        // Keep the top-left corner and full width fixed. Leave room for a down-scroll.
        double right=page.endX+W,bottom=v.top+2*h;
        if(valid && height==h && y(bottom)<=HEIGHT-PAD+1)return;
        height=h;
        ox=page.startX;oy=page.startY;
        bottom+=h*0.5;
        for(int i=0;i<page.cursor;i++){
            if(!page.shown(i))continue;
            Ink s=page.strokes.get(i);if(s.cut)continue;
            bottom=Math.max(bottom,s.bottom());
        }
        unit=Math.min((WIDTH-2*PAD)/(right-ox),(HEIGHT-2*PAD)/(bottom-oy));
        if(map==null)map=Bitmap.createBitmap(WIDTH,HEIGHT,Bitmap.Config.ARGB_8888);
        map.eraseColor(Color.TRANSPARENT);
        Canvas c=new Canvas(map);
        bounds.set(2,2,WIDTH-2,HEIGHT-2);
        p.setStyle(Paint.Style.FILL);p.setColor(WHITE);
        c.drawRoundRect(bounds,16,16,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2.5f);p.setColor(0xff555555);
        c.drawRoundRect(bounds,16,16,p);
        c.clipRect(8,8,WIDTH-8,HEIGHT-8);
        p.setColor(0xffbbbbbb);p.setStrokeWidth(2);
        c.drawLine(PAD,PAD,PAD+9,PAD,p);c.drawLine(PAD,PAD,PAD,PAD+9,p);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        // At this size most strokes are only a few pixels. Decimate long paths.
        paths.rewind();boolean cut=false;int batch=0,dots=0;
        for(int i=0;i<page.cursor;i++){
            if(!page.shown(i))continue;
            Ink s=page.strokes.get(i);
            if(cut && !s.cut){paintPaths(c,true);batch=0;cut=false;}
            if(dots>0 && (s.cut || dots==specks.length)){
                paintSpecks(c,dots);dots=0;
            }
            if(!s.cut && (s.size==1 || Math.max(s.r-s.l,s.b-s.t)*s.scale*unit<1.5)){
                specks[dots++]=x(s.originX+(s.l+s.r)*0.5*s.scale);
                specks[dots++]=y(s.originY+(s.t+s.b)*0.5*s.scale);
                continue;
            }
            if(cut!=s.cut || batch>=128){
                paintPaths(c,cut);batch=0;cut=s.cut;
            }
            float a=x(s.originX),b0=y(s.originY),k=(float)(s.scale*unit);
            long first=s.at(0);
            float u=a+Ink.x(first)*k,w=b0+Ink.y(first)*k;
            paths.moveTo(u,w);
            if(s.size==1 || Math.max(s.r-s.l,s.b-s.t)*k<1.25f){
                paths.lineTo(u+0.55f,w);
            }else{
                int step=Math.max(1,(s.size-1)/16);
                for(int j=step;j<s.size-1;j+=step){
                    long q=s.at(j);paths.lineTo(a+Ink.x(q)*k,b0+Ink.y(q)*k);
                }
                long end=s.at(s.size-1);paths.lineTo(a+Ink.x(end)*k,b0+Ink.y(end)*k);
            }
            batch++;
        }
        paintPaths(c,cut);
        if(dots>0)paintSpecks(c,dots);
        valid=true;
    }
    private void paintSpecks(Canvas c,int count){
        p.setColor(0xff686868);p.setStrokeWidth(1.9f);
        p.setAntiAlias(false);p.setStrokeCap(Paint.Cap.SQUARE);
        c.drawPoints(specks,0,count,p);
        p.setAntiAlias(true);p.setStrokeCap(Paint.Cap.ROUND);
    }
    private void paintPaths(Canvas c,boolean cut){
        if(paths.isEmpty())return;
        p.setColor(cut?WHITE:0xff686868);
        p.setStrokeWidth(cut?Math.max(1.5f,(float)(66*unit)):1.65f);
        c.drawPath(paths,p);paths.rewind();
    }
    void draw(Canvas c,Viewport v,int bar,float scale){
        if(!valid)return;
        c.save();c.translate(0,bar);c.scale(scale,scale);c.translate(inset,GAP);
        c.drawBitmap(map,0,0,null);
        float cx=x(v.left+W*0.5),cy=y(v.top+height*0.5);
        float dx=Math.max(5,(float)(W*unit/2)),dy=Math.max(6,(float)(height*unit/2));
        float l=Math.max(PAD,cx-dx),t=Math.max(PAD,cy-dy);
        bounds.set(l,t,l+2*dx,t+2*dy);
        p.setStyle(Paint.Style.FILL);p.setColor(0x1f000000);c.drawRect(bounds,p);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(6);p.setColor(WHITE);c.drawRect(bounds,p);
        p.setStrokeWidth(3.8f);p.setColor(BLACK);c.drawRect(bounds,p);
        c.restore();
    }
}
