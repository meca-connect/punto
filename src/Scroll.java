package mx.punto;

/** Two fingers move one continuous strip. Only their vertical travel matters. */
final class Scroll {
    private float first,second;
    private boolean active;
    void begin(float y,float v){first=y;second=v;active=false;}
    boolean move(Ink.Page page,Viewport from,Viewport to,float height,float y,float v){
        float a=y-first,b=v-second,dy=(a+b)*0.5f;
        if(!active){
            if(Math.abs(dy)<16||a*b<=0)return false;
            active=true;
        }
        double previous=to.top;
        to.set(from.left,page.clamp(from.top-dy,height),1);
        return to.top!=previous;
    }
}
