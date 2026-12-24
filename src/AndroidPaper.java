package mx.punto;

import android.graphics.*;

/** The toolbar and paper are cached separately. Only the ink mask changes on moves. */
final class AndroidPaper extends Paper {
    Canvas canvas;
    int iconAngle;
    @Override void beginIcon(int x,int y){
        canvas.save();
        canvas.rotate(iconAngle,x,y);
    }
    @Override void endIcon(){canvas.restore();}
    android.graphics.drawable.Drawable wordmark;
    @Override void brand(){
        if(wordmark==null){super.brand();return;}
        wordmark.setBounds(10,-28,190,152);
        wordmark.draw(canvas);
    }
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint black=new Paint(Paint.ANTI_ALIAS_FLAG);
    final Paint clear=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    // Immutable typed strokes can be reused across repaints. Keep this bounded
    // and local to one renderer so export workers never share Android layouts.
    private final android.util.LruCache<Ink,android.text.StaticLayout> layouts=
        new android.util.LruCache<>(16);
    AndroidPaper() {
        for (Paint p:new Paint[]{paint,black,clear}) {
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeJoin(Paint.Join.ROUND);
        }
        black.setColor(Color.BLACK);
        clear.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
    }
    void box(float l,float t,float w,float h,float radius,int color,float outline) {
        paint.setStyle(outline==0?Paint.Style.FILL:Paint.Style.STROKE);
        paint.setStrokeWidth(outline);paint.setColor(color);
        canvas.drawRoundRect(l,t,l+w,t+h,radius,radius,paint);
    }
    void point(float x,float y,float radius,int color) {
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);
        canvas.drawCircle(x,y,radius,paint);
    }
    void text(String s,float x,float y,int color,float size) {
        paint.setStyle(Paint.Style.FILL); paint.setColor(color);paint.setTextSize(size);
        if(paint.measureText(s)>267)s=android.text.TextUtils.ellipsize(s,
                new android.text.TextPaint(paint),267,android.text.TextUtils.TruncateAt.END).toString();
        canvas.drawText(s,x,y-(paint.ascent()+paint.descent())*0.5f,paint);
    }
    void line(int c,float width,float... xy){
        paint.setStyle(Paint.Style.STROKE);paint.setColor(c);paint.setStrokeWidth(width);
        path.rewind();path.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);
        canvas.drawPath(path,paint);
    }
    @Override void stroke(Ink s) {
        if(s.text!=null){
            canvas.save();canvas.translate(view.x(s.originX),view.y(s.originY));canvas.scale(view.zoom,view.zoom);
            android.text.StaticLayout layout=layouts.get(s);
            if(layout==null){
                layout=Typing.layout(s.text,(int)Ink.x(s.at(1)));layouts.put(s,layout);
            }
            layout.draw(canvas);canvas.restore();return;
        }
        if(s.size<3){super.stroke(s);return;}
        float x=view.x(s.originX),y=view.y(s.originY),m=s.scale*view.zoom;
        if(canvas.quickReject(x+s.l*m,y+s.t*m,x+s.r*m,y+s.b*m,Canvas.EdgeType.AA))return;
        // Batch replay instead of issuing one AA round cap for every raw event.
        Paint p=s.cut?clear:black;
        p.setStyle(Paint.Style.STROKE);
        long first=s.at(0);
        float width=Ink.width(first);
        path.rewind();path.moveTo(x+Ink.x(first)*m,y+Ink.y(first)*m);
        for(int i=1;i<s.size;i++) {
            long v=s.at(i);
            path.lineTo(x+Ink.x(v)*m,y+Ink.y(v)*m);
            if(Math.abs(Ink.width(v)-width)>=0.75f || i==s.size-1 || i%96==0){
                p.setStrokeWidth(Math.max(0.75f,m*(width+Ink.width(v))*0.5f));
                canvas.drawPath(path,p);
                width=Ink.width(v);
                path.rewind();path.moveTo(x+Ink.x(v)*m,y+Ink.y(v)*m);
            }
        }
        p.setStyle(Paint.Style.FILL);
    }
    void mark(float x,float y,float u,float v,float w,boolean cut) {
        Paint p=cut?clear:black;
        p.setStrokeWidth(w);
        if(x==u && y==v) canvas.drawCircle(x,y,w/2,p);
        else canvas.drawLine(x,y,u,v,p);
    }
}
