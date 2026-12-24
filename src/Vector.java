package mx.punto;

/** Swept capsule against pen segments. Includes a tap, a dot and fast crossings. */
final class Vector {
    static boolean hit(Ink s,Viewport v,float a,float b,float c,float d,float radius){
        if(v.x(s.right())<Math.min(a,c)-radius || v.x(s.left())>Math.max(a,c)+radius ||
           v.y(s.bottom())<Math.min(b,d)-radius || v.y(s.top())>Math.max(b,d)+radius)return false;
        float ox=v.x(s.originX),oy=v.y(s.originY),m=v.zoom*s.scale;
        float x=ox+Ink.x(s.at(0))*m,y=oy+Ink.y(s.at(0))*m;
        for(int i=0;i<s.size;i++){
            long p=s.at(i);
            float u=ox+Ink.x(p)*m,w=oy+Ink.y(p)*m,r=radius+Ink.width(p)*m*0.5f;
            if(Math.max(x,u)+r>=Math.min(a,c) && Math.min(x,u)-r<=Math.max(a,c)
                && Math.max(y,w)+r>=Math.min(b,d) && Math.min(y,w)-r<=Math.max(b,d)){
                float det=(c-a)*(w-y)-(d-b)*(u-x);
                if(det!=0){
                    float t=((x-a)*(w-y)-(y-b)*(u-x))/det;
                    float q=((x-a)*(d-b)-(y-b)*(c-a))/det;
                    if(t>=0 && t<=1 && q>=0 && q<=1)return true;
                }
                if(near(x,y,a,b,c,d,r)||near(u,w,a,b,c,d,r)||
                   near(a,b,x,y,u,w,r)||near(c,d,x,y,u,w,r))return true;
            }
            x=u;y=w;
        }
        return false;
    }
    private static boolean near(float x,float y,float a,float b,float c,float d,float r){
        float dx=c-a,dy=d-b,len=dx*dx+dy*dy;
        float t=len==0?0:Math.min(1,Math.max(0,((x-a)*dx+(y-b)*dy)/len));
        float ex=x-a-t*dx,ey=y-b-t*dy;
        return ex*ex+ey*ey<=r*r;
    }
}
