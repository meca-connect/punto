package mx.punto;

/** Geometry and icons in 1404-wide logical units, shared by the tablet and smoke test. */
abstract class Paper {
    static final int W=1404, BAR=124, STEP=60, BLACK=0xff111111, WHITE=0xffffffff;
    static final int PEN=0, RUBBER=1, UNDO=2, REDO=3, NOTES=4, TRASH=5,
                     PLAIN=6, DOTS=7, SQUARE=8, PLUS=9, SUMMARY=10;
    static final int[] X={72,176,304,404,625,913,1014,1108,1202,1332,807};
    final Viewport view=new Viewport();
    float visibleHeight=1748;
    String title="";
    static final int MID=BAR/2;
    static int tool(float x, float y) {
        if (y<4 || y>=BAR-4) return -1;
        for (int i=0;i<X.length;i++) if (Math.abs(x-X[i])<(i==NOTES?130:i>=PLAIN?47:50)) return i;
        return -1;
    }
    abstract void box(float l,float t,float w,float h,float radius,int color, float outline);
    abstract void line(int color, float width, float... xy);
    abstract void text(String label, float x, float y, int color, float size);
    abstract void point(float x,float y,float radius,int color);
    abstract void mark(float x0,float y0,float x1,float y1,float width,boolean cut);

    final void background(int grid, float height) {
        box(0,0,W,height,0,WHITE,0);
        visibleHeight=height;
        grid(grid,height,view);
    }
    final void grid(int grid,float height,Viewport v){
        if(grid==Ink.Page.PLAIN)return;
        float dx=v.gridStart(v.left,42),dy=v.gridStart(v.top,STEP/2),step=STEP*v.zoom;
        if(grid==Ink.Page.DOTS){
            float r=Math.min(4.2f,Math.max(1.35f,2.2f*v.zoom));
            for(float y=dy;y<height+r;y+=step)
                for(float x=dx;x<W+r;x+=step)point(x,y,r,0xffaaaaaa);
        } else {
            for(float y=dy;y<height;y+=step)line(0xffcccccc,1.4f,0,y,W,y);
            for(float x=dx;x<W;x+=step)line(0xffcccccc,1.4f,x,0,x,height);
        }
    }
    final void segment(Ink s,int i) {
        long p=s.at(Math.max(0,i-1)), q=s.at(i);
        float x=view.x(s.originX),y=view.y(s.originY),m=s.scale*view.zoom;
        mark(x+Ink.x(p)*m,y+Ink.y(p)*m,x+Ink.x(q)*m,y+Ink.y(q)*m,
            Math.max(0.75f,(Ink.width(p)+Ink.width(q))*0.5f*m),s.cut);
    }
    void stroke(Ink s){for(int i=0;i<s.size;i++) segment(s,i);}
    final void render(Ink.Page page, Ink damage) {
        for (int n=0;n<page.cursor;n++){
            Ink s=page.strokes.get(n);
            if(page.shown(n) && view.visible(s,visibleHeight) && (damage==null || s.overlaps(damage)))
                stroke(s);
        }
    }
    final void bar(Ink.Page page, boolean eraser, int current, int total, boolean problem) {
        box(0,0,W,BAR,0,WHITE,0);
        line(0xffaaaaaa,2,0,BAR-1,W,BAR-1);
        for(int x:new int[]{240,1267})line(0xffbbbbbb,2,x,42,x,82);
        for(int id=0;id<X.length;id++) {
            int x=X[id],y=MID;
            boolean active=(id==(eraser?RUBBER:PEN)) || id==PLAIN+page.grid;
            boolean off=(id==UNDO && page.cursor==0) || (id==REDO && page.cursor==page.strokes.size());
            int c=off ? 0xffbbbbbb : active && id<=RUBBER ? WHITE : BLACK;
            if(active && id<=RUBBER) box(x-42,y-42,84,84,22,BLACK,0);
            if(active && id>=PLAIN) box(x-34,y+34,68,5,2,BLACK,0);
            switch(id) {
                case PEN:
                    line(c,4.6f,x-21,y+21,x-16,y+4,x+9,y-21,x+21,y-9,x-4,y+16,x-21,y+21);
                    line(c,4,x+2,y-14,x+14,y-2);
                    line(c,4,x-16,y+4,x-4,y+16);
                    break;
                case RUBBER:
                    line(c,4.6f,x-8,y+18,x-22,y+4,x+3,y-21,x+21,y-3,x,y+18,x-8,y+18);
                    line(c,4,x-11,y-7,x+7,y+11);
                    line(c,4,x,y+18,x+22,y+18);
                    break;
                case UNDO: case REDO:
                    int d=id==UNDO?1:-1;
                    line(c,4.8f,x-7*d,y-21,x-21*d,y-7,x-7*d,y+7);
                    line(c,4.8f,x-21*d,y-7,x+7*d,y-7,x+13*d,y-6,x+18*d,y-3,
                        x+21*d,y+2,x+21*d,y+9,x+18*d,y+14,x+13*d,y+17,x+8*d,y+18,x-2*d,y+18);
                    break;
                case NOTES:
                    String name=title.isEmpty()?"Note "+(current<10?"0":"")+current:title;
                    if(name.length()>11)name=name.substring(0,10)+"…";
                    text(problem?"SAVE !":name,x-10,y,c,name.length()>8?25:31);
                    line(c,3.8f,x+94,y-4,x+104,y+6,x+114,y-4);
                    break;
                case SUMMARY:
                    box(x-43,y-40,86,80,19,BLACK,0);
                    for(int n=-1;n<=1;n++){
                        point(x-23,y+n*16,3,WHITE);
                        line(WHITE,4,x-10,y+n*16,x+23,y+n*16);
                    }
                    break;
                case TRASH:
                    line(c,4,x-20,y-13,x+20,y-13);
                    line(c,4,x-7,y-14,x-6,y-21,x+6,y-21,x+7,y-14);
                    line(c,4,x-15,y-7,x-13,y+19,x+13,y+19,x+15,y-7);
                    line(c,3,x-5,y-4,x-5,y+11);line(c,3,x+5,y-4,x+5,y+11);
                    break;
                case PLUS:
                    box(x-34,y-34,68,68,34,BLACK,3.5f);
                    line(c,4,x-15,y,x+15,y);line(c,4,x,y-15,x,y+15);break;
                case PLAIN:
                    box(x-16,y-20,32,40,4,c,4);break;
                case DOTS:
                    for(int a=-1;a<=1;a++) for(int b=-1;b<=1;b++)point(x+a*17,y+b*17,3.6f,c);
                    break;
                case SQUARE:
                    box(x-20,y-20,40,40,2,c,3.8f);
                    for(int a:new int[]{-7,7}) {
                        line(c,3,x+a,y-20,x+a,y+20);
                        line(c,3,x-20,y+a,x+20,y+a);
                    }
                    break;
            }
        }
    }
}
