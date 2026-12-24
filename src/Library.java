package mx.punto;

import android.app.Dialog;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.*;
import static mx.punto.Paper.*;

/** A lightweight full-screen note chooser. Thumbnails are rendered locally on demand. */
final class Library extends Dialog {
    private final Notebook.Sheet sheet;
    private final ExecutorService thumbnails=Executors.newSingleThreadExecutor();
    private final float scale;
    private final boolean trash;
    private volatile boolean closed;
    Library(Context context,Notebook.Sheet sheet){
        this(context,sheet,false);
    }
    Library(Context context,Notebook.Sheet sheet,boolean trash){
        super(context,sheet.theme.dialog);
        this.trash=trash;
        this.sheet=sheet;
        scale=sheet.barScale;
        setOnDismissListener(ignored->{sheet.feed().listener=null;closed=true;thumbnails.shutdownNow();});
    }
    int px(int n){return Math.round(scale*n);}
    private TextView label(String text,int size,boolean bold) {
        TextView t=new TextView(getContext());t.setText(text);t.setTextColor(sheet.theme.ink);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(size));
        return t;
    }
    private boolean markdown;
    private LinearLayout root;
    PanelBar top;
    PanelIcon themeButton;
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        root=new LinearLayout(getContext());
        root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(sheet.theme.paper);
        setContentView(root);display(false);
        sheet.feed().listener=()->{if(!closed&&markdown)display(true);};
    }
    ListView documents;
    AlertDialog confirmation;
    private void remove(int id){
        if(closed||id<=0||sheet.deleted(id)||sheet.trashed(id)!=trash||
            (confirmation!=null&&confirmation.isShowing()))return;
        confirmation=sheet.confirmDelete(id,()->{if(!closed)display(false);},
            trash?null:()->{dismiss();sheet.rename(id);});
    }
    void display(boolean md){
        markdown=md;root.removeAllViews();
        top=new PanelBar(root,sheet,()->{dismiss();if(trash)new Library(sheet.getContext(),sheet).show();});
        if(trash)top.heading("Archive");
        else{
            themeButton=top.icon(350,sheet.theme.dark?PanelIcon.Mark.SUN:PanelIcon.Mark.MOON,()->{
                sheet.toggleDark();
                root.setBackgroundColor(sheet.theme.paper);
                display(markdown);
            });
            top.tab(536,"Scrolls",!md,()->display(false));
            top.tab(X[NOTES]-14,"Markdown",md,()->display(true));
            top.icon(X[SUMMARY],PanelIcon.Mark.FIND,()->{dismiss();sheet.findInk();});
            top.icon(X[ARCHIVE],PanelIcon.Mark.ARCHIVE,()->{dismiss();new Library(sheet.getContext(),sheet,true).show();});
            PanelIcon logo=top.icon(X[PLUS],PanelIcon.Mark.CONNECT,()->{dismiss();sheet.openDocument(true);});
            ActionFeed.WORK.execute(()->{
                try{
                    if(!closed&&PlanLogin.signedIn(new PlanVault(sheet.getContext()).current()))
                        sheet.post(()->{if(!closed)logo.show(PanelIcon.Mark.ACCOUNT);});
                }catch(Exception ignored){}
            });
        }
        LinearLayout body=new TurningBody(root,sheet).content;
        ArrayList<Integer> ids=new ArrayList<>();
        if(!trash&&!md)ids.add(0);
        for(int id=sheet.total;id>0;id--)if(!sheet.deleted(id)&&sheet.trashed(id)==trash&&
            (!md||!sheet.feed().typed(id).isEmpty()||sheet.feed().hasContent(sheet.feed().document(id))))ids.add(id);
        if(ids.isEmpty()){
            body.addView(label(md?"No summaries yet":"Archive is empty",40,false),new LinearLayout.LayoutParams(-1,0,1));
            return;
        }
        if(md){
            ListView list=documents=new ListView(getContext());
            list.setAdapter(new BaseAdapter(){
                public int getCount(){return ids.size();}
                public Integer getItem(int i){return ids.get(i);}
                public long getItemId(int i){return ids.get(i);}
                public View getView(int i,View recycled,ViewGroup parent){
                    TextView v=recycled instanceof TextView?(TextView)recycled:label("",31,false);
                    v.setGravity(Gravity.START);v.setTypeface(Typeface.DEFAULT);
                    v.setPadding(px(64),px(42),px(64),px(42));v.setLineSpacing(px(5),1);
                    v.setText(Markdown.render(sheet.feed().markdown(ids.get(i)),px(31),sheet.theme));return v;
                }
            });
            list.setOnItemClickListener((p,v,i,id)->{dismiss();sheet.switchTo((int)id);});
            body.addView(list,new LinearLayout.LayoutParams(-1,0,1));return;
        }
        if(trash)body.addView(label("Hold to restore    /    × to delete",32,false),-1,px(94));
        GridView grid=new GridView(getContext());
        grid.setNumColumns(GridView.AUTO_FIT);grid.setColumnWidth(px(390));grid.setHorizontalSpacing(px(36));grid.setVerticalSpacing(px(34));
        grid.setPadding(px(42),0,px(42),px(40));grid.setClipToPadding(false);
        grid.setBackgroundColor(sheet.theme.paper);grid.setSelector(new android.graphics.drawable.ColorDrawable(sheet.theme.paper));
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return ids.size();}
            public Integer getItem(int position){return ids.get(position);}
            public long getItemId(int position){return getItem(position);}
            public View getView(int position,View recycled,ViewGroup parent){
                Card c=recycled instanceof Card?(Card)recycled:new Card();
                c.bind(getItem(position));return c;
            }
        });
        // Each card owns its tap and hold targets. A grid scroll cancels both.
        body.addView(grid,new LinearLayout.LayoutParams(-1,0,1));
    }
    private final class Card extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        volatile int id=-1;
        Bitmap image;
        String name;
        static final int HOLD_MS=550;
        Card(){
            super(Library.this.getContext());
            p.setColorFilter(sheet.theme.display.getColorFilter());
            setOnClickListener(v->{if(!trash&&!closed){dismiss();sheet.switchTo(id);}});
            setOnLongClickListener(v->{
                if(id<=0||closed)return false;
                if(trash){dismiss();sheet.restoreNote(id);}else remove(id);
                return true;
            });
        }
        float downX,downY;
        long downTime;
        boolean active,deleteTarget;
        final Runnable held=()->{
            if(active&&!deleteTarget&&isShown()){
                active=false;performLongClick();
            }
        };
        private void cancelPress(){removeCallbacks(held);active=false;}
        private boolean overDelete(float x,float y){
            return trash&&x>=getWidth()-px(108)&&y>=getHeight()-px(100)&&x<getWidth()&&y<getHeight();
        }
        @Override protected void onDetachedFromWindow(){cancelPress();super.onDetachedFromWindow();}
        @Override public boolean onTouchEvent(MotionEvent event){
            float x=event.getX(),y=event.getY();
            switch(event.getActionMasked()){
                case MotionEvent.ACTION_DOWN:
                    cancelPress();active=true;downX=x;downY=y;downTime=event.getEventTime();
                    deleteTarget=overDelete(x,y);
                    if(!deleteTarget&&id>0)postDelayed(held,HOLD_MS);
                    return true;
                case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_POINTER_DOWN:
                    cancelPress();return true;
                case MotionEvent.ACTION_MOVE:case MotionEvent.ACTION_UP:
                    if(!active)return true;
                    if(Math.abs(x-downX)>px(28)||Math.abs(y-downY)>px(28)||overDelete(x,y)!=deleteTarget){
                        cancelPress();return true;
                    }
                    if(event.getActionMasked()==MotionEvent.ACTION_UP){
                        cancelPress();
                        if(deleteTarget)remove(id);
                        else if(id>0&&event.getEventTime()-downTime>=HOLD_MS)performLongClick();
                        else performClick();
                    }
                    return true;
                default:return true;
            }
        }
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),Math.round(1.46f*MeasureSpec.getSize(w)));}
        void bind(final int n){
            if(id==n)return;
            cancelPress();id=n;image=null;
            name=sheet.nameOf(n);
            setContentDescription(n==0?"New scroll":trash?name+", hold to restore":name+", hold to rename or delete");
            invalidate();
            if(n==0||closed)return;
            thumbnails.execute(()->{
                if(id!=n || closed)return;
                try{
                    Ink.Page data=sheet.disk.open(n,false);
                    Bitmap bm=Bitmap.createBitmap(350,436,Bitmap.Config.RGB_565);
                    bm.eraseColor(WHITE);
                    AndroidPaper art=new AndroidPaper();
                    sheet.position(n,data,art.view);
                    art.visibleHeight=1748;
                    // Transparent erasers from the first release need an ink layer.
                    Bitmap strokes=Bitmap.createBitmap(350,436,Bitmap.Config.ARGB_8888);
                    art.canvas=new Canvas(strokes);
                    float z=350f/W;
                    art.canvas.scale(z,z);art.canvas.clipRect(0,0,W,art.visibleHeight);
                    art.render(data,null);
                    new Canvas(bm).drawBitmap(strokes,0,0,null);
                    post(()->{if(!closed && id==n){image=bm;invalidate();}});
                }catch(IOException ignored){ /* Opening the note reports the read error. */ }
            });
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth()/scale,h=getHeight()/scale;
            c.save();c.scale(scale,scale);
            p.setColor(id==sheet.current?BLACK:0xffadadad);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(id==sheet.current?4:2);
            c.drawRoundRect(3,3,w-3,h-3,23,23,p);
            p.setStyle(Paint.Style.FILL);p.setColor(BLACK);
            if(id==0){
                p.setStrokeWidth(5);p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(w/2-30,202,w/2+30,202,p);c.drawLine(w/2,172,w/2,232,p);
                p.setTextAlign(Paint.Align.CENTER);p.setTextSize(34);
                c.drawText("New scroll",w/2,305,p);
            }else{
                if(image!=null)c.drawBitmap(image,null,new RectF(24,22,w-24,22+(w-48)*436/350),p);
                p.setColor(0xffd0d0d0);p.setStrokeWidth(2);c.drawLine(24,h-92,w-24,h-92,p);
                p.setTextAlign(Paint.Align.LEFT);p.setTextSize(34);p.setColor(BLACK);
                String nameShown=android.text.TextUtils.ellipsize(name,new android.text.TextPaint(p),
                    w-125,android.text.TextUtils.TruncateAt.END).toString();
                c.drawText(nameShown,26,h-34,p);
                if(trash){
                    p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(5);
                    c.drawLine(w-68,h-62,w-36,h-30,p);c.drawLine(w-68,h-30,w-36,h-62,p);
                }else if(id==sheet.current)c.drawCircle(w-40,h-44,10,p);
            }
            c.restore();
        }
    }
}
