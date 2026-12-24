package mx.punto;

import android.graphics.*;
import android.text.*;

/** First strip only. The frame lives below the ink and never enters the stroke stream. */
final class TitleBox {
    static final int L=52,R=1352,T=28,B=236;
    final TextPaint pen=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    String label="",name="";
    boolean enabled,hasInk;
    static boolean touches(Ink s){
        return s.text==null&&!s.cut&&s.left()<R&&s.right()>L&&s.top()<B&&s.bottom()>T;
    }
    static boolean written(Ink.Page page){
        for(int i=0;i<page.cursor;i++)if(page.shown(i)&&touches(page.strokes.get(i)))return true;
        return false;
    }
    void bind(boolean active,int id,String title,Ink.Page page){
        enabled=active;
        if(!enabled)return;
        label="TITLE     /     "+(id<10?"0":"")+id;
        pen.setTextSize(68);pen.setTypeface(Typeface.DEFAULT_BOLD);
        name=TextUtils.ellipsize(title,pen,R-L-80,TextUtils.TruncateAt.END).toString();
        hasInk=written(page);
    }
    void draw(Canvas c,Viewport view,int bar,float scale){
        if(!enabled||view.top>B)return;
        c.save();c.clipRect(0,bar,c.getWidth(),c.getHeight());
        c.translate(0,bar);c.scale(scale,scale);c.translate(view.x(0),view.y(0));
        pen.setStyle(Paint.Style.FILL);pen.setColor(Color.WHITE);c.drawRect(L,T,R,B,pen);
        pen.setColor(0xff888888);pen.setStrokeWidth(2);pen.setStyle(Paint.Style.STROKE);
        c.drawRect(L,T,R,B,pen);
        pen.setStyle(Paint.Style.FILL);pen.setColor(Paper.BLACK);
        c.drawRect(L,T,L+52,T+7,pen);
        pen.setTypeface(Typeface.MONOSPACE);pen.setTextSize(23);
        c.drawText(label,L+28,T+44,pen);
        if(!hasInk){
            pen.setTypeface(Typeface.DEFAULT_BOLD);pen.setTextSize(68);
            pen.setColor(name.isEmpty()?0xffaaaaaa:Paper.BLACK);
            c.drawText(name.isEmpty()?"Title":name,L+28,B-43,pen);
        }
        c.restore();
    }
}
