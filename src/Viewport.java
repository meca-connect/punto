package mx.punto;

/** Top-left document position and magnification. Stroke points remain pen-local. */
final class Viewport {
    static final double LIMIT=1e12;
    static final float MIN=0.25f,MAX=5;
    double left,top;
    float zoom=1;
    void set(double x,double y,float z){
        if(!Double.isFinite(x)||!Double.isFinite(y)||!Float.isFinite(z))return;
        left=Math.max(-LIMIT,Math.min(LIMIT,x));
        top=Math.max(-LIMIT,Math.min(LIMIT,y));
        zoom=Math.max(MIN,Math.min(MAX,z));
    }
    void copy(Viewport v){set(v.left,v.top,v.zoom);}
    void navigate(Ink.Page page,double x,double y){
        set(Math.max(page.startX,Math.min(page.endX,x)),Math.max(page.startY,y),1);
    }
    boolean findInk(Ink.Page page,float height){
        for(int i=page.cursor-1;i>=0;i--){
            Ink s=page.strokes.get(i);
            if(s.cut || !page.shown(i))continue;
            long last=s.at(s.size-1);
            navigate(page,Math.floor((s.originX+Ink.x(last)*s.scale)/Paper.W)*Paper.W,
                s.originY+Ink.y(last)*s.scale-height/2.0);
            return true;
        }
        return false;
    }
    // On older wide notes, repeated Find ink jumps to the next occupied strip.
    // Keep legacy coordinates and erase indices intact without enabling horizontal drags.
    boolean nextStrip(Ink.Page page,float height){
        if(page.startX==0&&page.endX==0)return findInk(page,height);
        double next=Double.POSITIVE_INFINITY,first=Double.POSITIVE_INFINITY;
        double nextY=0,firstY=0;
        for(int i=page.cursor-1;i>=0;i--){
            Ink s=page.strokes.get(i);
            if(s.cut||!page.shown(i))continue;
            double l=Math.floor((s.left()+Ink.PEN_PAD*s.scale)/Paper.W)*Paper.W;
            double r=Math.floor((s.right()-Ink.PEN_PAD*s.scale)/Paper.W)*Paper.W;
            for(double col=l;col<=r;col+=Paper.W){
                double x=Math.max(page.startX,Math.min(page.endX,col));
                if(x<first){first=x;firstY=s.top();}
                if(x>left&&x<next){next=x;nextY=s.top();}
            }
        }
        if(!Double.isFinite(first))return false;
        if(Double.isFinite(next))navigate(page,next,nextY-height/2);
        else navigate(page,first,firstY-height/2);
        return true;
    }
    double docX(float x){return left+x/(double)zoom;}
    double docY(float y){return top+y/(double)zoom;}
    float x(double doc){return (float)((doc-left)*zoom);}
    float y(double doc){return (float)((doc-top)*zoom);}
    void transform(Viewport from,float x0,float y0,float x1,float y1,float ratio){
        float mag=Math.max(MIN,Math.min(MAX,from.zoom*ratio));
        set(from.docX(x0)-x1/(double)mag,from.docY(y0)-y1/(double)mag,mag);
    }
    boolean visible(Ink s,float h){
        return s.right()>=left && s.bottom()>=top && s.left()<=docX(Paper.W) && s.top()<=docY(h);
    }
    float gridStart(double origin,int offset) {
        double residue=(offset-origin)%Paper.STEP;
        if(residue<0)residue+=Paper.STEP;
        return (float)((residue-Paper.STEP)*zoom);
    }
}
