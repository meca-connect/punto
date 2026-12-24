package mx.punto;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import static mx.punto.Paper.*;

/** Same drawing geometry as the cached writing toolbar, with native touch targets. */
final class PanelBar extends FrameLayout {
    private final float scale;
    private final Notebook.Sheet sheet;
    private final AndroidPaper art=new AndroidPaper();
    private String heading="";

    PanelBar(LinearLayout parent,Notebook.Sheet sheet,Runnable back){
        super(parent.getContext());
        this.sheet=sheet;
        scale=sheet.barScale;
        art.wordmark=getContext().getDrawable(getResources().getIdentifier("hitch","drawable",getContext().getPackageName()));
        setBackgroundColor(WHITE);
        setWillNotDraw(false);
        parent.addView(this,-1,sheet.barPx);
        icon(Paper.X[PEN],PanelIcon.Mark.BACK,back);
    }
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        sheet.bars.add(this);
        rotateIcons(sheet.art.iconAngle);
    }
    @Override protected void onDetachedFromWindow(){
        sheet.bars.remove(this);
        super.onDetachedFromWindow();
    }
    void rotateIcons(int angle){
        for(int i=0;i<getChildCount();i++){
            View child=getChildAt(i);
            if(child instanceof PanelIcon)child.setRotation(angle);
        }
    }
    private void place(View child,int x,int width){
        LayoutParams params=new LayoutParams(Math.round(width*scale),Math.round(ICON_SIZE*scale),Gravity.CENTER);
        child.setTranslationX((x-W*.5f)*scale);
        addView(child,params);
    }
    PanelIcon icon(int x,PanelIcon.Mark mark,Runnable action){
        PanelIcon button=new PanelIcon(getContext(),mark,action);
        button.setRotation(sheet.art.iconAngle);
        place(button,x,ICON_SIZE);
        return button;
    }
    void heading(String text){
        heading=text;setContentDescription(text);invalidate();
    }
    void tab(int x,String text,boolean selected,Runnable action){
        TextView v=new TextView(getContext());
        v.setText(text);v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,TITLE_SIZE*scale);
        v.setTypeface(art.paint.getTypeface());
        v.setTextColor(selected?BLACK:0xff666666);
        v.setSelected(selected);
        v.setOnClickListener(ignore->action.run());
        place(v,x,280);
        if(selected){
            View marker=new View(getContext());
            marker.setBackgroundColor(BLACK);
            LayoutParams params=new LayoutParams(Math.round(v.getPaint().measureText(text)),Math.round(5*scale),Gravity.CENTER);
            marker.setTranslationX((x-W*.5f)*scale);
            marker.setTranslationY(34*scale);
            addView(marker,params);
        }
    }
    @Override public void draw(Canvas c){
        if(!sheet.theme.dark){super.draw(c);return;}
        int state=c.saveLayer(0,0,getWidth(),getHeight(),sheet.theme.display);
        super.draw(c);
        c.restoreToCount(state);
    }
    @Override protected void onDraw(Canvas c){
        c.save();
        c.translate(barOrigin(getWidth(),scale),0);c.scale(scale,scale);
        art.canvas=c;art.barFrame();
        if(!heading.isEmpty())art.barTitle(heading);
        art.canvas=null;
        c.restore();
    }
}
