package mx.punto;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.LinearLayout;

/** Shared geometry and touch targets for the library and document reader. */
final class PanelIcon extends View {
    enum Mark {
        BACK("Back"), MORE("More"), UPDATE("Update"), READING("Updating"),
        CONNECT("Connect ChatGPT"), RESUME("Resume automatic updates");
        final String label;
        Mark(String label){this.label=label;}
    }
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private Drawable logo;
    private Mark mark;

    PanelIcon(LinearLayout bar,int size,Mark initial,Runnable action){
        super(bar.getContext());
        setFocusable(true);
        setOnClickListener(v->action.run());
        ink.setStrokeJoin(Paint.Join.ROUND);
        ink.setStrokeCap(Paint.Cap.ROUND);
        ink.setStrokeWidth(5);
        show(initial);
        bar.addView(this,size,size);
    }
    void show(Mark next){
        if(mark==next)return;
        mark=next;
        setContentDescription(mark.label);
        if(mark==Mark.CONNECT&&logo==null){
            int id=getResources().getIdentifier("openai","drawable",getContext().getPackageName());
            logo=getContext().getDrawable(id).mutate();
            logo.setBounds(28,28,84,84);logo.setTint(0xff999999);
        }
        invalidate();
    }
    @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
    @Override protected void onDraw(Canvas canvas){
        canvas.save();
        canvas.scale(getWidth()/112f,getHeight()/112f);
        ink.setStyle(Paint.Style.STROKE);
        ink.setColor(!isEnabled()||isPressed()?0xff999999:Paper.BLACK);
        path.rewind();
        switch(mark){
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
            case CONNECT:
                logo.draw(canvas);break;
            case READING:case UPDATE:
                canvas.drawArc(33,33,79,79,9,320,false,ink);
                path.moveTo(61,44);path.lineTo(77,46);path.lineTo(79,30);
                canvas.drawPath(path,ink);break;
        }
        canvas.restore();
    }
}
