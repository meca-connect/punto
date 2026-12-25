package mx.punto;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.content.Context;

/** Shared geometry and touch targets for the library and document reader. */
final class PanelIcon extends View {
    enum Mark {
        MOON("Dark mode"), SUN("Light mode"), FIND("Search scrolls, hold to find ink"), ARCHIVE("Archive"), ACCOUNT("ChatGPT account"),
        SIZE("Reading size"),
        COPY("Copy Markdown"), SAVE("Save .md"),
        BACK("Back"), MORE("More"), UPDATE("Update"), READING("Updating"),
        CONNECT("Connect ChatGPT"), RESUME("Resume automatic updates");
        final String label;
        Mark(String label){this.label=label;}
    }
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private Drawable logo;
    private Mark mark;
    private AndroidPaper art;

    PanelIcon(Context context,Mark initial,Runnable action){
        super(context);
        setFocusable(true);
        setOnClickListener(v->action.run());
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeWidth(5);
        show(initial);
    }
    void show(Mark next){
        if(mark==next)return;
        mark=next;
        setContentDescription(mark.label);
        if(mark==Mark.ARCHIVE)art=new AndroidPaper();
        if((mark==Mark.CONNECT||mark==Mark.ACCOUNT)&&logo==null){
            int id=getResources().getIdentifier("openai","drawable",getContext().getPackageName());
            logo=getContext().getDrawable(id).mutate();
            logo.setBounds(31,31,81,81);
        }
        invalidate();
    }
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
    @Override protected void onDraw(Canvas canvas){
        canvas.save();
        float scale=getWidth()/(float)Paper.ICON_SIZE;
        canvas.scale(scale,scale);
        canvas.translate(Paper.ICON_SIZE*.5f-56,Paper.ICON_SIZE*.5f-56);
        ink.setStyle(Paint.Style.STROKE);
        ink.setColor(!isEnabled()||isPressed()?0xff999999:Paper.BLACK);
        path.rewind();
        switch(mark){
            case MOON:
                path.moveTo(57,32);
                path.cubicTo(24,30,22,81,56,81);
                path.cubicTo(68,81,76,74,80,65);
                path.cubicTo(58,68,45,50,57,32);
                canvas.drawPath(path,ink);break;
            case SUN:
                canvas.drawCircle(56,56,13,ink);
                for(int i=0;i<8;i++){
                    canvas.drawLine(56,30,56,34,ink);
                    canvas.rotate(45,56,56);
                }
                break;
            case SIZE:
                ink.setStyle(Paint.Style.FILL);
                ink.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
                ink.setTextSize(44);ink.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("Aa",56,72,ink);break;
            case FIND:
                canvas.drawCircle(51,51,17,ink);
                canvas.drawLine(64,64,79,79,ink);break;
            case ARCHIVE:
                art.canvas=canvas;art.archiveIcon(56,56,ink.getColor());art.canvas=null;break;
            case COPY:
                canvas.drawRoundRect(45,43,76,79,3,3,ink);
                path.moveTo(35,67);path.lineTo(35,33);path.lineTo(64,33);
                canvas.drawPath(path,ink);break;
            case SAVE:
                canvas.drawLine(56,32,56,63,ink);
                path.moveTo(43,51);path.lineTo(56,64);path.lineTo(69,51);
                path.moveTo(34,66);path.lineTo(34,77);path.lineTo(78,77);path.lineTo(78,66);
                canvas.drawPath(path,ink);break;
            case BACK:
                path.moveTo(66,34);path.lineTo(44,56);path.lineTo(66,78);
                canvas.drawPath(path,ink);break;
            case MORE:
                ink.setStyle(Paint.Style.FILL);
                for(int x=34;x<=78;x+=22)canvas.drawCircle(x,56,5,ink);
                break;
            case RESUME:
                path.moveTo(41,33);path.lineTo(78,56);path.lineTo(41,79);path.close();
                canvas.drawPath(path,ink);break;
            case CONNECT:case ACCOUNT:
                logo.setTint(mark==Mark.CONNECT?0xff999999:ink.getColor());
                logo.draw(canvas);break;
            case READING:case UPDATE:
                canvas.drawArc(33,33,79,79,9,320,false,ink);
                path.moveTo(61,44);path.lineTo(77,46);path.lineTo(79,30);
                canvas.drawPath(path,ink);break;
        }
        canvas.restore();
    }
}
