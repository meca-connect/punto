package mx.punto;

/** Recognize a short A-B-A-B movement using a direction chosen by first travel. */
final class Rub {
    static final int CAP=192;
    final float[] xs=new float[CAP],ys=new float[CAP];
    int size,turns;
    boolean armed;
    private float dx,dy,peak,sign;
    private long start;
    void begin(float x,float y,long time){
        size=1;xs[0]=x;ys[0]=y;start=time;
        turns=0;dx=dy=peak=0;sign=1;armed=true;
    }
    boolean push(float x,float y,long time){
        if(!armed)return false;
        float u=x-xs[0],v=y-ys[0];
        if(time-start>650 || size>=CAP || u*u+v*v>205*205){
            armed=false;return false;
        }
        xs[size]=x;ys[size]=y;size++;
        if(dx==0 && dy==0) {
            float length=(float)Math.hypot(u,v);
            if(length>=28){dx=u/length;dy=v/length;peak=length;}
            return false;
        }
        if(Math.abs(u*dy-v*dx)>76){armed=false;return false;}
        float z=u*dx+v*dy;
        if(sign*(z-peak)>0)peak=z;
        else if(sign*(peak-z)>=29){
            sign=-sign;peak=z;
            if(++turns==2){armed=false;return true;}
        }
        return false;
    }
}
