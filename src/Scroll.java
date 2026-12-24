package mx.punto;

/** Two fingers moving together. A changing distance alone never changes scale or scrolls. */
final class Scroll {
    private float ax,ay,bx,by;
    private int axis;
    void begin(float x,float y,float u,float v){ax=x;ay=y;bx=u;by=v;axis=0;}
    boolean move(Ink.Page page,Viewport from,Viewport to,float x,float y,float u,float v){
        float dx1=x-ax,dy1=y-ay,dx2=u-bx,dy2=v-by;
        float dx=(dx1+dx2)/2,dy=(dy1+dy2)/2;
        if(axis==0){
            if(Math.max(Math.abs(dx),Math.abs(dy))<16)return false;
            if(dx1*dx2+dy1*dy2<=0)return false;
            axis=Math.abs(dx)>Math.abs(dy)*1.45f?1:2;
        }
        double lastX=to.left,lastY=to.top;
        to.navigate(page,from.left-(axis==1?dx:0),from.top-(axis==2?dy:0));
        return lastX!=to.left || lastY!=to.top;
    }
}
