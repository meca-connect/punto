package mx.punto;

/** Geometry and icons in 1404-wide logical units, shared by the tablet and smoke test. */
abstract class Paper {
    static final int W=1404, BAR=124, STEP=60, BLACK=0xff111111, WHITE=0xffffffff;
    static final int PEN=0, RUBBER=1, UNDO=2, REDO=3, NOTES=4, ARCHIVE=5,
                     PLUS=6, SUMMARY=7;
    static final int[] X={254,354,470,570,854,1210,1330,1100};
    static final int WIFI=658;
    final Viewport view=new Viewport();
    float visibleHeight=1748;
    String title="";
    static final int MID=BAR/2;
    static int tool(float x, float y) {
        if (y<4 || y>=BAR-4) return -1;
        if(x>=12&&x<192)return NOTES;
        for(int i=0;i<X.length;i++)if(Math.abs(x-X[i])<(i==NOTES?152:49))return i;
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
        float dx=view.gridStart(view.left,42),dy=view.gridStart(view.top,STEP/2),step=STEP*view.zoom;
        float r=Math.min(4.2f,Math.max(1.35f,2.2f*view.zoom));
        for(float y=dy;y<height+r;y+=step)
            for(float x=dx;x<W+r;x+=step)point(x,y,r,0xffaaaaaa);
    }
    final void segment(Ink s,int i) {
        long p=s.at(Math.max(0,i-1)), q=s.at(i);
        float x=view.x(s.originX),y=view.y(s.originY),m=s.scale*view.zoom;
        mark(x+Ink.x(p)*m,y+Ink.y(p)*m,x+Ink.x(q)*m,y+Ink.y(q)*m,
            Math.max(0.75f,(Ink.width(p)+Ink.width(q))*0.5f*m),s.cut);
    }
    void stroke(Ink s){for(int i=0;i<s.size;i++) segment(s,i);}
    final void render(Ink.Page page, Ink damage) {
        renderRegion(page,view.left,view.top,view.docX(W),view.docY(visibleHeight),damage);
    }
    final void renderRegion(Ink.Page page,double left,double top,double right,double bottom,Ink damage){
        for(int first=0;first<page.cursor;first+=Ink.Page.BLOCK){
            if(!page.intersects(first,top,bottom))continue;
            int end=Math.min(page.cursor,first+Ink.Page.BLOCK);
            for(int n=first;n<end;n++){
                Ink s=page.strokes.get(n);
                if(page.shown(n)&&s.bottom()>=top&&s.top()<=bottom&&s.right()>=left&&s.left()<=right
                    &&(damage==null||s.overlaps(damage)))stroke(s);
            }
        }
    }
    void brand(){text("hitch.",99,MID,BLACK,48);}
    static final int TITLE_SIZE=32, ICON_SIZE=96;
    static float barOrigin(int width,float scale){return (width-W*scale)*.5f;}
    final void barFrame(){
        box(0,0,W,BAR,0,WHITE,0);
        brand();
        line(BLACK,2,24,BAR-2,W-24,BAR-2);
        for(int x:new int[]{195,1040,1270})line(0xffaaaaaa,2,x,37,x,87);
    }
    final void barTitle(String name){
        text(name,X[NOTES]-14,MID,BLACK,name.length()>16?27:TITLE_SIZE);
    }
    final void archiveIcon(int x,int y,int c){
        box(x-24,y-19,48,12,2,c,4);
        box(x-20,y-7,40,28,2,c,4);
        line(c,4,x-6,y+3,x+6,y+3);
    }
    void beginIcon(int x,int y){}
    void endIcon(){}
    final void bar(Ink.Page page, boolean eraser, int current, int total, boolean problem) {
        barFrame();
        line(0xffaaaaaa,2,412,37,412,87);
        for(int id=0;id<X.length;id++) {
            int x=X[id],y=MID;
            boolean active=(id==(eraser?RUBBER:PEN));
            boolean off=(id==UNDO && page.cursor==0) || (id==REDO && page.cursor==page.strokes.size());
            int c=off?0xffb0b0b0:active?WHITE:BLACK;
            if(active)box(x-39,y-39,78,78,9,BLACK,0);
            if(id==NOTES){
                String name=title.isEmpty()?"Scroll "+(current<10?"0":"")+current:title;
                barTitle(problem?"SAVE !":name);
                x+=141; // Pivot the dropdown arrow independently of the title.
            }
            beginIcon(x,y);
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
                    line(c,4,x-10,y-5,x,y+5,x+10,y-5);
                    break;
                case SUMMARY:
                    for(int n=-1;n<=1;n++){
                        box(x-24,y+n*16-3,6,6,1,c,0);
                        line(c,4.5f,x-7,y+n*16,x+(n==1?12:24),y+n*16);
                    }
                    break;
                case ARCHIVE:
                    archiveIcon(x,y,c);break;
                case PLUS:
                    line(c,5,x-22,y,x+22,y);line(c,5,x,y-22,x,y+22);break;
            }
            endIcon();
        }
    }
}
