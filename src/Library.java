package mx.punto;

import android.app.Dialog;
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
        super(context,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        this.trash=trash;
        this.sheet=sheet;
        scale=sheet.scale;
        setOnDismissListener(ignored->{closed=true;thumbnails.shutdownNow();});
    }
    int px(int n){return Math.round(scale*n);}
    private TextView label(String text,int size,boolean bold) {
        TextView t=new TextView(getContext());t.setText(text);t.setTextColor(BLACK);
        t.setGravity(Gravity.CENTER);
        t.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(size));
        return t;
    }
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout root=new LinearLayout(getContext());
        root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(WHITE);
        LinearLayout top=new LinearLayout(getContext());top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(px(42),0,px(42),0);
        TextView title=label(trash?"Trash":"Notes",64,true);title.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
        top.addView(title,new LinearLayout.LayoutParams(0,px(188),1));
        if(!trash){
            TextView start=label("Start",34,false);
            start.setOnClickListener(v->{dismiss();sheet.goToStart();});
            top.addView(start,px(152),px(104));
            TextView find=label("Find ink",34,false);
            find.setOnClickListener(v->{dismiss();sheet.findInk();});
            top.addView(find,px(212),px(104));
            TextView finger=label("",32,false);
            finger.setText(sheet.prefs.getBoolean("fingerErase",true)?"Finger erase on":"Finger erase off");
            finger.setOnClickListener(v->{
                boolean on=!sheet.prefs.getBoolean("fingerErase",true);
                sheet.prefs.edit().putBoolean("fingerErase",on).apply();
                finger.setText(on?"Finger erase on":"Finger erase off");
            });
            top.addView(finger,px(318),px(104));
        }
        TextView section=label(trash?"Notes":"Trash",34,false);
        section.setOnClickListener(v->{dismiss();new Library(sheet.getContext(),sheet,!trash).show();});
        top.addView(section,px(162),px(104));
        TextView close=label("Done",34,false);
        close.setOnClickListener(v->dismiss());
        top.addView(close,px(148),px(104));root.addView(top);
        if(!trash){
            TextView ask=label("Summary    /    "+sheet.nameOf(sheet.current),35,true);
            ask.setSingleLine(true);
            ask.setEllipsize(android.text.TextUtils.TruncateAt.END);
            ask.setTextColor(WHITE);
            android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
            bg.setColor(BLACK);bg.setCornerRadius(px(18));ask.setBackground(bg);
            LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,px(105));
            params.setMargins(px(42),0,px(42),px(38));root.addView(ask,params);
            ask.setOnClickListener(v->{dismiss();sheet.openDocument();});
        }
        ArrayList<Integer> ids=new ArrayList<>();
        if(!trash)ids.add(0);
        for(int id=sheet.total;id>0;id--)if(sheet.trashed(id)==trash)ids.add(id);
        if(ids.isEmpty()){
            root.addView(label("Trash is empty",40,false),new LinearLayout.LayoutParams(-1,0,1));
            setContentView(root);return;
        }
        if(trash)root.addView(label("Tap a note to restore it",32,false),-1,px(94));
        GridView grid=new GridView(getContext());
        grid.setNumColumns(2);grid.setHorizontalSpacing(px(36));grid.setVerticalSpacing(px(34));
        grid.setPadding(px(42),0,px(42),px(40));grid.setClipToPadding(false);
        grid.setBackgroundColor(WHITE);grid.setSelector(new android.graphics.drawable.ColorDrawable(WHITE));
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return ids.size();}
            public Integer getItem(int position){return ids.get(position);}
            public long getItemId(int position){return getItem(position);}
            public View getView(int position,View recycled,ViewGroup parent){
                Card c=recycled instanceof Card?(Card)recycled:new Card();
                c.bind(getItem(position));return c;
            }
        });
        grid.setOnItemClickListener((p,v,index,id)->{
            dismiss();
            if(trash)sheet.restoreNote((int)id);
            else sheet.switchTo((int)id);
        });
        grid.setOnItemLongClickListener((p,v,index,id)->{
            if(trash)return false;
            if(id==0)return true;
            dismiss();sheet.rename((int)id);return true;
        });
        root.addView(grid,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
    }
    private final class Card extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        volatile int id=-1;
        Bitmap image;
        String name;
        Card(){super(Library.this.getContext());}
        @Override protected void onMeasure(int w,int h){setMeasuredDimension(MeasureSpec.getSize(w),px(496));}
        void bind(final int n){
            if(id==n)return;
            id=n;image=null;
            name=sheet.nameOf(n);
            setContentDescription(n==0?"New note":name);
            invalidate();
            if(n==0||closed)return;
            thumbnails.execute(()->{
                if(id!=n || closed)return;
                try{
                    Ink.Page data=sheet.disk.open(n,false);
                    Bitmap bm=Bitmap.createBitmap(550,304,Bitmap.Config.RGB_565);
                    bm.eraseColor(WHITE);
                    AndroidPaper art=new AndroidPaper();
                    sheet.position(n,data,art.view);
                    art.visibleHeight=sheet.ink.getHeight()/scale;
                    // Transparent erasers from the first release need an ink layer.
                    Bitmap strokes=Bitmap.createBitmap(550,304,Bitmap.Config.ARGB_8888);
                    art.canvas=new Canvas(strokes);
                    float z=Math.min(550f/W,304f/art.visibleHeight);
                    art.canvas.translate((550-W*z)*0.5f,0);
                    art.canvas.scale(z,z);art.canvas.clipRect(0,0,W,art.visibleHeight);
                    art.render(data,null);
                    new Canvas(bm).drawBitmap(strokes,0,0,null);
                    post(()->{if(!closed && id==n){image=bm;invalidate();}});
                }catch(IOException ignored){ /* Opening the note reports the read error. */ }
            });
        }
        @Override protected void onDraw(Canvas c){
            float w=getWidth()/scale;
            c.save();c.scale(scale,scale);
            p.setColor(id==sheet.current?BLACK:0xffadadad);p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(id==sheet.current?4:2);
            c.drawRoundRect(3,3,w-3,491,23,23,p);
            p.setStyle(Paint.Style.FILL);p.setColor(BLACK);
            if(id==0){
                p.setStrokeWidth(5);p.setStrokeCap(Paint.Cap.ROUND);
                c.drawLine(w/2-30,202,w/2+30,202,p);c.drawLine(w/2,172,w/2,232,p);
                p.setTextAlign(Paint.Align.CENTER);p.setTextSize(34);
                c.drawText("New note",w/2,305,p);
            }else{
                if(image!=null)c.drawBitmap(image,null,new RectF(38,34,w-38,350),p);
                p.setColor(0xffd0d0d0);p.setStrokeWidth(2);c.drawLine(32,385,w-32,385,p);
                p.setTextAlign(Paint.Align.LEFT);p.setTextSize(34);p.setColor(BLACK);
                String nameShown=android.text.TextUtils.ellipsize(name,new android.text.TextPaint(p),
                    w-125,android.text.TextUtils.TruncateAt.END).toString();
                c.drawText(nameShown,38,450,p);
                if(id==sheet.current)c.drawCircle(w-56,438,10,p);
            }
            c.restore();
        }
    }
}
