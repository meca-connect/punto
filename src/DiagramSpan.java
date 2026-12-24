package mx.punto;

import android.graphics.*;
import android.text.*;
import android.text.style.ReplacementSpan;
import java.util.*;
import org.json.*;

/** Native e-ink rendering. No browser, scripts, fonts or network assets. */
final class DiagramSpan extends ReplacementSpan {
    private final TextPaint pen=new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final ArrayList<Box> boxes=new ArrayList<>();
    private final ArrayList<Path> paths=new ArrayList<>();
    private final int width,size;
    private int height;
    private final class Box {
        final StaticLayout text;
        final RectF rect=new RectF();
        Box(String label,int w){
            text=StaticLayout.Builder.obtain(label,0,label.length(),pen,w-size)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false).build();
        }
        void place(float x,int y,int w,int h){
            rect.set(x-w/2f,y,x+w/2f,y+h);
            boxes.add(this);
        }
    }
    private DiagramSpan(Diagram g,int size,int width){
        this.width=width;this.size=size;
        pen.setTextSize(size);pen.setColor(Paper.BLACK);
        pen.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        height=size/2;
        if(!layers(g))pairs(g);
        height+=size/2;
    }
    private void link(float x,float y,float ex,float ey,boolean arrow){
        Path p=new Path();p.moveTo(x,y);p.lineTo(ex,ey);
        if(arrow){
            double angle=Math.atan2(ey-y,ex-x);
            for(double turn:new double[]{-.5,.5}){
                p.moveTo(ex,ey);
                p.lineTo(ex-size*.52f*(float)Math.cos(angle+turn),ey-size*.52f*(float)Math.sin(angle+turn));
            }
        }
        paths.add(p);
    }
    private boolean layers(Diagram g){
        int n=g.nodes.size();
        int[] depth=new int[n];
        int max=0;
        for(int pass=0;pass<n;pass++){
            boolean changed=false;
            for(Diagram.Edge e:g.edges)if(depth[e.to]<=depth[e.from]){
                depth[e.to]=depth[e.from]+1;
                max=Math.max(max,depth[e.to]);changed=true;
            }
            if(!changed)break;
            if(pass==n-1)return false;
        }
        int[] count=new int[max+1];
        for(int layer:depth)if(++count[layer]>4)return false;
        for(Diagram.Edge e:g.edges)if(depth[e.to]!=depth[e.from]+1)return false;
        Box[] node=new Box[n];
        for(int layer=0;layer<=max;layer++){
            int step=width/count[layer],w=Math.min(14*size,step-size),h=2*size;
            for(int i=0;i<n;i++)if(depth[i]==layer){
                node[i]=new Box(g.nodes.get(i),w);
                h=Math.max(h,node[i].text.getHeight()+size);
            }
            int pos=0;
            for(int i=0;i<n;i++)if(depth[i]==layer)
                node[i].place(step*(.5f+pos++),height,w,h);
            height+=h+(layer==max?0:2*size);
        }
        for(Diagram.Edge e:g.edges){
            RectF a=node[e.from].rect,b=node[e.to].rect;
            float shift=Math.max(-.32f,Math.min(.32f,(b.centerX()-a.centerX())/width));
            link(a.centerX()+shift*a.width(),a.bottom,b.centerX()-shift*b.width(),b.top,e.arrow);
        }
        return true;
    }
    // Keep direction and every label legible even for cycles and long cross-links.
    private void pairs(Diagram g){
        int w=width/2-2*size;
        for(Diagram.Edge e:g.edges){
            Box a=new Box(g.nodes.get(e.from),w),b=new Box(g.nodes.get(e.to),w);
            int h=Math.max(a.text.getHeight(),b.text.getHeight())+size;
            a.place(width/4f-size/2f,height,w,h);
            b.place(width*.75f+size/2f,height,w,h);
            link(a.rect.right,a.rect.centerY(),b.rect.left,b.rect.centerY(),e.arrow);
            height+=h+size/2;
        }
    }
    @Override public int getSize(Paint paint,CharSequence text,int start,int end,Paint.FontMetricsInt fm){
        if(fm!=null){fm.ascent=fm.top=-height;fm.descent=fm.bottom=0;}
        return width;
    }
    @Override public void draw(Canvas c,CharSequence content,int start,int end,float x,int top,int y,int bottom,Paint paint){
        c.save();c.translate(x,y-height);
        pen.setColor(paint.getColor());
        pen.setStrokeWidth(Math.max(2,size*.09f));pen.setStrokeJoin(Paint.Join.ROUND);
        pen.setStyle(Paint.Style.STROKE);
        for(Path link:paths)c.drawPath(link,pen);
        for(Box b:boxes){
            pen.setStyle(Paint.Style.STROKE);
            c.drawRoundRect(b.rect,size*.35f,size*.35f,pen);
            c.save();
            c.translate(b.rect.centerX()-b.text.getWidth()/2f,b.rect.centerY()-b.text.getHeight()/2f);
            pen.setStyle(Paint.Style.FILL);
            b.text.draw(c);
            c.restore();
        }
        c.restore();
    }
    static void add(SpannableStringBuilder out,Diagram g,int size,int width){
        if(out.length()>0)out.append('\n');
        int at=out.length();
        out.append('\ufffc');
        out.setSpan(new DiagramSpan(g,size,width),at,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    static void append(SpannableStringBuilder out,JSONObject doc,int size,int width){
        JSONArray graphs=doc.optJSONArray("diagrams");
        for(int i=0;graphs!=null&&i<graphs.length();i++){
            Diagram g=Diagram.read(graphs.optJSONObject(i));
            if(g!=null)add(out,g,size,width);
        }
    }
}
