package mx.punto;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import android.util.TypedValue;
import org.json.JSONObject;

/** A sibling of the paper. It never participates in the ink bitmap or exported images. */
final class TranscriptStrip extends LinearLayout {
    final Notebook.Sheet sheet;
    final TextView status,body;
    final ScrollView scroll;
    private int id;
    private String shown;
    private boolean followAfterLayout;
    private final float unit;
    private int px(int value){return Math.round(unit*value);}
    TranscriptStrip(Notebook owner,Notebook.Sheet sheet){
        super(owner);
        this.sheet=sheet;
        unit=getResources().getDisplayMetrics().widthPixels/(float)Paper.W;
        setOrientation(VERTICAL);
        setBackgroundColor(Color.WHITE);
        View rule=new View(owner);rule.setBackgroundColor(Paper.BLACK);
        addView(rule,-1,px(3));
        status=new TextView(owner);
        status.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(25));
        status.setTypeface(Typeface.MONOSPACE);
        status.setTextColor(0xff505050);
        status.setPadding(px(46),px(17),px(46),px(12));
        status.setOnClickListener(v->sheet.openDocument());
        addView(status,-1,-2);
        scroll=new ScrollView(owner);
        scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        scroll.setSmoothScrollingEnabled(false);
        body=new TextView(owner);
        body.setPadding(px(46),px(6),px(46),px(24));
        body.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(35));
        body.setTextColor(Paper.BLACK);
        body.setLineSpacing(px(8),1);
        body.setTextIsSelectable(true);
        body.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(followAfterLayout){
                followAfterLayout=false;
                scroll.scrollTo(0,Math.max(0,body.getHeight()-scroll.getHeight()));
            }
        });
        scroll.addView(body,-1,-2);
        addView(scroll,new LayoutParams(-1,0,1));
    }
    void bind(){
        id=sheet.current;
        boolean visible=sheet.prefs.getBoolean("transcriptStrip."+id,false);
        sheet.art.transcriptVisible=visible;
        setVisibility(visible?VISIBLE:GONE);
        followAfterLayout=false;shown=null;body.setText("");scroll.scrollTo(0,0);
        sheet.header();sheet.invalidate(0,0,sheet.getWidth(),sheet.barPx);
        if(visible)update();
    }
    void toggle(){
        boolean opening=!sheet.art.transcriptVisible;
        sheet.prefs.edit().putBoolean("transcriptStrip."+sheet.current,opening).apply();
        bind();
        if(opening)sheet.feed().opened(id,true);
    }
    void pending(){
        if(sheet.art.transcriptVisible&&id==sheet.current&&!status.getText().equals("TRANSCRIPT   ·   Pending"))
            status.setText("TRANSCRIPT   ·   Pending");
    }
    void update(){
        if(!sheet.art.transcriptVisible||id!=sheet.current)return;
        ActionFeed feed=sheet.feed();
        JSONObject doc=feed.document(id);
        String text=doc.optString("transcript");
        boolean chart=Diagram.present(doc);
        String state=feed.statusFor(id);
        if(!feed.enabled(id))state="Paused";
        else if(feed.account().isEmpty())state="Connect ChatGPT";
        else if(!Double.isFinite(sheet.page.inkBottom()))state="Write above";
        else if("Up to date.".equals(state))state=text.isEmpty()&&!chart?"No handwriting recognized":"";
        String label="TRANSCRIPT"+(state.isEmpty()?"":"   ·   "+state);
        if(!label.contentEquals(status.getText()))status.setText(label);
        String key=text+"\n"+doc.optString("diagrams");
        if(key.equals(shown))return;
        followAfterLayout=shown==null||!scroll.canScrollVertically(1);
        shown=key;
        android.text.SpannableStringBuilder content=new android.text.SpannableStringBuilder(text);
        if(chart)DiagramSpan.append(content,doc,px(31),px(1300));
        body.setText(content);
    }
    @Override public boolean dispatchTouchEvent(MotionEvent e){
        boolean handled=super.dispatchTouchEvent(e);
        int action=e.getActionMasked();
        if((action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)&&sheet.live==null)
            sheet.wet.clear();
        return handled;
    }
}
