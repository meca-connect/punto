package mx.punto;

import android.graphics.*;
import static mx.punto.Paper.*;

/** Fixed edge controls, outside the stored ink and the images sent for recognition. */
final class Margins {
    static final int BUBBLE=1,RAIL=2;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float top,travel,length;
    private int target;
    private float downY,downX;
    boolean dragging;
    private String count="00";
    private boolean unread;
    Margins(){
        p.setTextAlign(Paint.Align.CENTER);p.setTypeface(Typeface.MONOSPACE);p.setTextSize(30);
    }
    void colors(ColorFilter filter){p.setColorFilter(filter);}
    static float bubbleY(float height){return height-76;}
    void insights(int n,boolean fresh){
        count=n>99?"99+":n<10?"0"+n:""+n;unread=fresh;
    }
    void layout(Ink.Page page,Viewport v,float h){
        double range=page.limit(h)-page.startY;
        float track=h-80;
        length=Math.min(track,Math.max(24,(float)(track*h/(range+h))));
        travel=track-length;
        top=40+(range<=0?0:(float)(travel*(v.top-page.startY)/range));
    }
    // Do not union every pen lift with the full height of the right margin.
    void updateRail(android.view.View sheet,Ink.Page page,Viewport v,float scale,float h){
        float oldTop=top,oldEnd=top+length;
        boolean visible=travel>0;
        layout(page,v,h);
        if(!visible&&travel<=0)return;
        float end=top+length;
        float start=Math.min(oldTop,top),stop=Math.max(oldEnd,end);
        if(visible&&travel>0){
            if(top==oldTop)start=Math.min(oldEnd,end);
            if(end==oldEnd)stop=Math.max(oldTop,top);
        }else if(visible){start=oldTop;stop=oldEnd;}
        else{start=top;stop=end;}
        if(start<stop)sheet.invalidate((int)((W-31)*scale)-2,(int)(start*scale)-2,
            (int)((W-16)*scale)+2,(int)(stop*scale)+2);
    }
    void draw(Canvas c,Ink.Page page,Viewport v,float scale,float h){
        layout(page,v,h);
        c.save();c.scale(scale,scale);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xffbbbbbb);c.drawRect(W-25,40,W-22,h-40,p);
        if(travel>0){
            p.setColor(BLACK);c.drawRect(W-31,top,W-16,top+length,p);
        }
        float y=bubbleY(h);
        p.setColor(unread?BLACK:WHITE);c.drawCircle(48,y,36,p);
        p.setColor(BLACK);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);
        c.drawCircle(48,y,36,p);
        p.setStyle(Paint.Style.FILL);p.setColor(unread?WHITE:BLACK);
        c.drawText(count,48,y-(p.ascent()+p.descent())/2,p);
        c.restore();
    }
    boolean begin(float x,float y,float h){
        downX=x;downY=y;dragging=false;
        target=x<=104&&Math.abs(y-bubbleY(h))<58?BUBBLE:x>=W-72&&travel>0?RAIL:0;
        return target!=0;
    }
    void cancel(){target=0;dragging=false;}
    boolean active(){return target!=0;}
    boolean bubble(){return target==BUBBLE;}
    boolean drag(float x,float y,Ink.Page page,Viewport anchor,Viewport preview,float h){
        if(!dragging&&Math.abs(x-downX)>40){cancel();return false;}
        if(target==BUBBLE){if(Math.abs(y-downY)>24)cancel();return false;}
        if(target!=RAIL||travel<=0||(!dragging&&Math.abs(y-downY)<16))return false;
        dragging=true;
        double next=anchor.top+(y-downY)*(page.limit(h)-page.startY)/travel;
        preview.set(anchor.left,page.clamp(next,h),1);return true;
    }
    void step(Ink.Page page,Viewport v,float h){
        double distance=downY<top+length/2?-h*.5:h*.5;
        v.set(v.left,page.clamp(v.top+distance,h),1);
    }
}
