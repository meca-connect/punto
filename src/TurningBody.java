package mx.punto;

import android.view.*;
import android.widget.LinearLayout;

/** Rotate the content below the fixed physical header. Android transforms touch,
 * hover and historical pen points through the same matrix used to draw it. */
final class TurningBody extends ViewGroup {
    private final Notebook.Sheet sheet;
    final LinearLayout content;

    TurningBody(LinearLayout parent,Notebook.Sheet sheet){
        super(parent.getContext());
        this.sheet=sheet;
        content=new LinearLayout(getContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.setMotionEventSplittingEnabled(false);
        addView(content);
        parent.addView(this,new LinearLayout.LayoutParams(-1,0,1));
        turn(sheet.art.iconAngle);
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        sheet.bodies.add(this);
        turn(sheet.art.iconAngle);
    }
    @Override protected void onDetachedFromWindow(){
        sheet.bodies.remove(this);
        super.onDetachedFromWindow();
    }
    void turn(int angle){
        if(content.getRotation()==angle)return;
        content.setRotation(angle);
        requestLayout();
        invalidate();
    }
    @Override protected void onMeasure(int wSpec,int hSpec){
        int w=MeasureSpec.getSize(wSpec),h=MeasureSpec.getSize(hSpec);
        setMeasuredDimension(w,h);
        boolean sideways=((int)content.getRotation()%180)!=0;
        content.measure(MeasureSpec.makeMeasureSpec(sideways?h:w,MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(sideways?w:h,MeasureSpec.EXACTLY));
    }
    @Override protected void onLayout(boolean changed,int left,int top,int right,int bottom){
        int w=content.getMeasuredWidth(),h=content.getMeasuredHeight();
        int x=(getWidth()-w)/2,y=(getHeight()-h)/2;
        content.layout(x,y,x+w,y+h);
    }
}
