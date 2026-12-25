package mx.punto;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.*;
import javax.imageio.ImageIO;

/** Run the real JNI core and page code on the desktop, using a reference Java2D surface. */
final class Check extends Paper {
    // Compare the acceleration structures with an exhaustive scan, including
    // unusually long strokes, a negative origin, hidden ink and a redo branch.
    static void indexedErase(){
        java.util.Random random=new java.util.Random(3001);
        Viewport v=new Viewport();
        v.set(-430,1e8,1.25f);
        Ink.Page page=new Ink.Page();
        for(int i=0;i<1300;i++){
            Ink s=new Ink(false,v);
            int x=random.nextInt(W),y=random.nextInt(5400);
            s.input(x,y,.7f,false);
            s.input(x+30,i%23==0?40:y+80,.6f,true);
            page.commit(s);
        }
        for(int pass=0;pass<4;pass++){
            if(pass==1)for(int i=0;i<5;i++)page.undo();
            if(pass==2){
                Ink branch=new Ink(false,v);
                branch.input(100,20,.7f,false);branch.input(100,1720,.7f,true);
                page.commit(branch);
            }
            if(pass==3){page.rebuild();v.top+=1400;}
            page.prepareErase(v,1748);
            java.util.BitSet expected=new java.util.BitSet();
            Ink eraser=Ink.erase();
            int[] hits={0};
            for(int j=0;j<40;j++){
                float x=random.nextInt(W),y=random.nextInt(1748);
                float u=x+random.nextInt(80),w=j%6==0?1700:y+36;
                for(int i=0;i<page.cursor;i++){
                    Ink s=page.strokes.get(i);
                    if(!s.cut&&page.shown(i)&&v.visible(s,1748)&&Vector.hit(s,v,x,y,u,w,19))expected.set(i);
                }
                page.eraseNearby(eraser,v,x,y,u,w,19,s->hits[0]++);
                assert expected.equals(eraser.targets)&&hits[0]==expected.cardinality();
            }
            page.commit(eraser);
            if(pass==2){page.undo();page.redo();}
        }
    }
    private Graphics2D g;
    static final int H=1872;
    final BufferedImage front=new BufferedImage(W,H,BufferedImage.TYPE_INT_ARGB);
    final BufferedImage sheet=new BufferedImage(W,H-BAR,BufferedImage.TYPE_INT_ARGB);
    final BufferedImage pen=new BufferedImage(W,H-BAR,BufferedImage.TYPE_INT_ARGB);
    void start(BufferedImage image) {
        if(g!=null)g.dispose();
        g=image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    }
    void brush(int color, float w){
        g.setColor(new Color(color,true));
        g.setStroke(new BasicStroke(w,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
    }
    void box(float l,float t,float w,float h,float radius,int c,float outline){
        RoundRectangle2D shape=new RoundRectangle2D.Float(l,t,w,h,radius*2,radius*2);
        brush(c,outline); if(outline==0)g.fill(shape);else g.draw(shape);
    }
    void point(float x,float y,float r,int c){
        brush(c,1);g.fill(new Ellipse2D.Float(x-r,y-r,2*r,2*r));
    }
    void line(int color,float w,float... xy){
        brush(color,w);Path2D p=new Path2D.Float();p.moveTo(xy[0],xy[1]);
        for(int i=2;i<xy.length;i+=2)p.lineTo(xy[i],xy[i+1]);
        g.draw(p);
    }
    void text(String label,float x,float y,int color,float size){
        g.setColor(new Color(color,true)); g.setFont(new Font("SansSerif",0,(int)size));
        FontMetrics m=g.getFontMetrics();
        g.drawString(label,x-m.stringWidth(label)/2f,y+(m.getAscent()-m.getDescent())/2f);
    }
    void mark(float a,float b,float x,float y,float w,boolean cut){
        g.setComposite(cut?AlphaComposite.Clear:AlphaComposite.SrcOver);
        line(0xff000000,w,a,b,x,y);g.setComposite(AlphaComposite.SrcOver);
    }
    void draw(Ink.Page page) {
        start(sheet);background(page.grid,H-BAR);
        start(pen);g.setComposite(AlphaComposite.Clear);g.fillRect(0,0,W,H-BAR);
        g.setComposite(AlphaComposite.SrcOver);render(page,null);
        start(front);g.drawImage(sheet,0,BAR,null);g.drawImage(pen,0,BAR,null);
        bar(page,false,1,1,false);
    }
    byte[] bytes(Ink.Page p)throws IOException{
        ByteArrayOutputStream out=new ByteArrayOutputStream(); p.freeze().write(out);
        return out.toByteArray();
    }
    Ink.Page load(byte[] buf)throws IOException{
        return Ink.Snapshot.read(new ByteArrayInputStream(buf),buf.length);
    }
    void run()throws Exception {
        for(int i=0;i<X.length;i++)assert tool(X[i],MID)==i;
        assert tool(10,BAR+2)==-1;
        assert tool(90,MID)==NOTES&&tool(WIFI,MID)==-1;
        Ink a=new Ink(false); assert a.input(90,150,0.2f,false);
        assert !a.input(90,150,0.3f,false);
        assert !a.input(90.125f,150,0.3f,false);
        assert a.input(90.125f,150,0.5f,true);
        assert Ink.x(a.at(1))==90.125f;
        a.input(900,150,0.9f,false);a.input(1000,150,0,true);
        assert Ink.width(a.at(2))>Ink.width(a.at(0));
        assert Ink.width(a.at(3))==Ink.width(a.at(2));
        Ink.Page p=new Ink.Page(); p.commit(a);
        Ink cut=new Ink(true);cut.input(402,70,0,false);cut.input(402,350,0,true);
        assert cut.overlaps(a);assert Ink.width(cut.at(0))==66;
        assert Ink.y(cut.at(1))==350;
        p.commit(cut);
        for(int style=0;style<3;style++){
            p.grid=style;draw(p);
            assert front.getRGB(402,150+BAR)==sheet.getRGB(402,150);
            assert (front.getRGB(225,150+BAR)&255)<15;
            assert p.undo()==cut;
            draw(p);
            assert (front.getRGB(402,150+BAR)&255)<15;
            assert p.redo()==cut;
        }
        p.undo();
        byte[] serialized=bytes(p);
        ByteArrayOutputStream linked=new ByteArrayOutputStream();
        p.freeze().write(linked,"Viaje a México.md");
        Ink.Page typed=new Ink.Page();typed.commit(Ink.typed("Hola",105,300,760,62,-1));
        typed.commit(Ink.typed("Hola, José",105,300,760,62,0));
        ByteArrayOutputStream binary=new ByteArrayOutputStream();typed.freeze().write(binary,"Scroll.md");
        typed=load(binary.toByteArray());assert !typed.shown(0)&&typed.strokes.get(1).text.equals("Hola, José");
        typed.undo();assert typed.shown(0);typed.redo();assert !typed.shown(0);
        assert load(linked.toByteArray()).markdownRef.equals("Viaje a México.md");
        try{p.freeze().write(linked,"../file.md");throw new AssertionError();}
        catch(IOException expected){}
        Ink.Page back=load(serialized);
        assert back.grid==2 && back.cursor==1 && back.redo().cut;
        back.undo(); back.commit(a);assert back.redo()==null;
        for(int i=0;i<serialized.length;i++) {
            byte[] bad=serialized.clone(); bad[i]^=1;
            try {load(bad);throw new AssertionError("undetected corruption");} catch(IOException ok){}
            try {load(java.util.Arrays.copyOf(serialized,i));throw new AssertionError("truncation");}catch(IOException ok){}
        }
        Ink big=new Ink(false);
        long before=System.nanoTime();
        for(int i=0;i<100000;i++)big.input(30+i%1300,i%1710,(i%250)/249f,false);
        long us=(System.nanoTime()-before)/1000;
        Ink.Page full=new Ink.Page();full.commit(big);
        assert load(bytes(full)).strokes.get(0).size==100000;
        System.out.println("100k samples via desktop JNI and stroke storage: "+us+" us. Not display latency.");
        Ink.Page fresh=new Ink.Page();
        draw(fresh);ImageIO.write(front,"png",new File("dist/Punto-preview.png"));
        System.out.println("PASS: toolbar, pressure, final sample, all papers, eraser compositing, undo, redo, branch, binary IO, corruption and truncation");
    }
    static void desktopSmoke() {
        Try t=new Try();t.setSize(W,H);
        for(int id:new int[]{501,506,502}) {
            int x=id==501?100:id==506?300:500;
            t.dispatchEvent(new java.awt.event.MouseEvent(t,id,1,0,x,600,1,false,id==506?0:1));
        }
        assert t.page().cursor==1;
        assert (t.art.pen.getRGB(300,600-BAR)>>>24)==255;
        t.choose(RUBBER);
        for(int id:new int[]{501,502})
            t.dispatchEvent(new java.awt.event.MouseEvent(t,id,2,0,300,600,1,false,1));
        assert t.page().cursor==2 && t.art.pen.getRGB(300,600-BAR)==0;
        t.choose(PLUS);
        assert t.page().grid==1 && t.page().cursor==0;
        t.open(0);t.choose(UNDO);
        assert t.page().cursor==1 && (t.art.pen.getRGB(300,600-BAR)>>>24)==255;
        t.choose(REDO);t.open(1);t.choose(PEN);
        assert t.index==1 && t.page().grid==1 && !t.eraser;
        System.out.println("PASS: interactive desktop scratchpad smoke test");
    }
    void continuous() throws Exception {
        Scroll scroll=new Scroll();
        Viewport from=new Viewport(),to=new Viewport();
        Ink.Page bounds=new Ink.Page();
        scroll.begin(100,100);
        assert !scroll.move(bounds,from,to,1748,100,100);
        assert !scroll.move(bounds,from,to,1748,150,150);
        assert !scroll.move(bounds,from,to,1748,0,0);
        Ink deep=new Ink(false);deep.input(250,6000,.6f,true);bounds.commit(deep);
        assert bounds.clamp(99999,1748)==deep.bottom()-874;
        bounds.undo();assert bounds.limit(1748)==0;bounds.redo();
        to.navigate(bounds,9999999,9999999);
        assert to.left==0 && to.top==9999999;
        for(int i=0;i<50;i++){
            from.set(0,3200,1);to.copy(from);
            scroll.begin(100,100);
            assert !scroll.move(bounds,from,to,1748,107,108);
            assert !scroll.move(bounds,from,to,1748,60,140);
            assert !scroll.move(bounds,from,to,1748,180,100);
            assert scroll.move(bounds,from,to,1748,180,200);
            assert to.left==0 && to.top==3110 && to.zoom==1;
            assert scroll.move(bounds,from,to,1748,190,210);
            assert to.left==0 && to.top==3100;
            assert scroll.move(bounds,from,to,1748,0,0);
            assert to.left==0 && to.top==3300;
            scroll.begin(100,100);
            assert !scroll.move(bounds,from,to,1748,95,90);
        }
        assert !to.findInk(new Ink.Page(),1750);
        Ink.Page legacy=new Ink.Page();
        for(int x:new int[]{0,2*W,4*W}){
            from.set(x,300,1);
            Ink ink=new Ink(false,from);ink.input(68,80,.5f,true);legacy.commit(ink);
        }
        legacy=load(bytes(legacy));
        assert to.findInk(legacy,1748)&&to.visible(legacy.strokes.get(2),1748);
        from.copy(to);scroll.begin(500,600);
        assert scroll.move(legacy,from,to,100,300,400)&&to.left==from.left;
        assert to.nextStrip(legacy,1748)&&to.visible(legacy.strokes.get(0),1748);
        assert to.nextStrip(legacy,1748)&&to.visible(legacy.strokes.get(1),1748);
        Rub rub=new Rub();
        rub.begin(42,51,0);
        assert !rub.push(105,51,60) && !rub.push(42,58,100) && rub.push(100,50,190);
        rub.begin(0,0,0);for(int i=0;i<40;i++)assert !rub.push(0,i*8,i*12);
        rub.begin(0,0,0);assert !rub.push(80,0,20) && !rub.push(15,0,80) && !rub.push(75,0,700);
        Viewport v=new Viewport();v.set(-5000000,9000000,2);
        double x=v.docX(100), y=v.docY(200);
        v.transform(v,100,200,300,400,1.5f);
        assert Math.abs(v.docX(300)-x)<0.001 && Math.abs(v.docY(400)-y)<0.001;
        Ink.Page n=new Ink.Page();
        for(int i=0;i<3;i++){
            Ink s=new Ink(false,v);s.input(10,200*i,0.5f,false);s.input(500,200*i,0.5f,true);n.commit(s);
        }
        Ink pass=Ink.erase();
        n.prepareErase(v,1748);
        assert !n.eraseNearby(pass,v,40,90,70,90,15);
        assert n.eraseNearby(pass,v,300,100,300,500,20);
        assert !n.eraseNearby(pass,v,300,100,300,500,20);
        n.rebuild();assert n.shown(1)&&n.shown(2);
        pass=Ink.erase();n.prepareErase(v,1748);
        assert n.eraseNearby(pass,v,300,100,300,500,20);n.commit(pass);
        assert n.shown(0)&&!n.shown(1)&&!n.shown(2);
        assert to.findInk(n,1748) && to.zoom==1;
        assert to.left==v.left && Math.abs(to.x(v.docX(500))-500f/v.zoom)<0.001 && to.y(v.docY(0))==874;
        Ink.Page priorWide=new Ink.Page();
        from.set(7*W,-350,0.5f);
        Ink right=new Ink(false,from);right.input(W-1,20,0.5f,true);priorWide.commit(right);
        priorWide.undo();
        priorWide=load(bytes(priorWide));
        to.navigate(priorWide,1000000,-10000);
        assert to.left==8*W && to.top==-350;
        priorWide.redo();
        assert to.findInk(priorWide,1748) && to.visible(priorWide.strokes.get(0),1748);
        assert to.top==-350 && to.left==8*W;
        n=load(bytes(n));assert !n.shown(2);
        n.undo();assert n.shown(1) && n.shown(2);
        n=load(bytes(n));n.redo();assert !n.shown(1);
        assert !view.visible(n.strokes.get(1),1748);
        v.transform(v,10,200,20,400,0.1f);
        assert Vector.hit(n.strokes.get(1),v,20,400,20,400,1);
        java.util.zip.CRC32 crc=new java.util.zip.CRC32();
        java.nio.ByteBuffer old=java.nio.ByteBuffer.allocate(32);
        old.putInt(0x50554e01).putInt(2).putInt(1).putInt(1).putInt(1).putLong(40L<<40);
        crc.update(old.array(),0,28);old.putInt((int)crc.getValue());
        Ink.Page prior=load(old.array());
        assert prior.grid==2 && prior.cursor==1 && prior.strokes.get(0).scale==1;
        assert load(bytes(prior)).strokes.get(0).at(0)==40L<<40;
        System.out.println("PASS: vertical-only two-finger scroll, find ink, v1 compatibility, legacy scaling, rub recognition, cancelled and multi-stroke erase history");
    }
    void actions() throws Exception {
        UpdateQueue queue=new UpdateQueue();
        queue.add(1,0);queue.add(2,0);
        assert queue.next()==1 && queue.delay(0)==0;
        queue.edit(1,100,20000);
        assert queue.next()==2;
        queue.edit(2,150,UpdateQueue.PAUSE);queue.edit(1,200,20000);
        assert queue.next()==2 && queue.delay(1000)==4150;
        queue.add(2,1010); // reconnect leaves the edit deadline intact
        assert queue.delay(5000)==150;
        queue.edit(2,5149,UpdateQueue.PAUSE);
        assert queue.delay(5150)==4999;
        queue.remove(2);assert queue.next()==1 && queue.delay(5150)==15050;
        queue.now(1,5150);assert queue.delay(5150)==0;
        queue.remove(1);assert queue.isEmpty();
        queue.edit(2,150,1500);queue.edit(2,350,1500);
        assert queue.delay(400)==1450;
        Ink.Page single=new Ink.Page(),wide=new Ink.Page();
        Viewport origin=new Viewport();
        origin.set(-420,900,1);
        for(int y:new int[]{200,500}){
            Ink s=new Ink(false,origin);s.input(60,y,0.5f,false);s.input(230,y,0.5f,true);single.commit(s);
        }
        for(int offset:new int[]{0,12000}){
            origin.set(offset==0?0:4000,offset,1);
            Ink s=new Ink(false,origin);s.input(60,300,0.6f,true);wide.commit(s);
        }
        String revision=InkRegions.revision(wide);
        wide=load(bytes(wide));
        assert revision.equals(InkRegions.revision(wide));
        for(Ink.Page p:new Ink.Page[]{single,wide,wide,single}){
            InkRegions regions=new InkRegions(p);
            assert regions.areas.size()==(p==wide?2:1);
            assert regions.focus()==(p==wide?1:0);
            for(int i=0;i<regions.areas.size();i++){
                InkRegions.Area a=regions.areas.get(i);
                view.set(a.x,a.y,1);
                draw(p);
                if(p==wide){
                    int u=i==0?107:315, v=i==0?107:851;
                    assert (pen.getRGB(u,v)>>>24)>80 : "missing ink at "+u+","+v;
                }
            }
        }
        wide.undo();
        assert new InkRegions(wide).focus()==0;
        assert new InkRegions(wide).areas.size()==1 && !revision.equals(InkRegions.revision(wide));
        wide.redo();
        assert revision.equals(InkRegions.revision(wide));
        Ink pass=Ink.erase();pass.targets.set(0);pass.targets.set(1);wide.commit(pass);
        assert new InkRegions(wide).areas.isEmpty() && new InkRegions(wide).focus()==-1;
        assert InkRegions.revision(wide).equals(InkRegions.revision(new Ink.Page()));
        wide.undo();assert revision.equals(InkRegions.revision(wide));
        System.out.println("PASS: per-note timers, both note orders, off-screen ink pixels, erase/undo revisions");
    }
    public static void main(String[] args)throws Exception{
        ModelCheck.run();
        indexedErase();
        System.out.println("PASS: indexed erasing matches exhaustive hit tests across undo, redo and branching");
        new Check().actions();
        new Check().continuous();
        new Check().run();
        EventQueue.invokeAndWait(Check::desktopSmoke);
    }
}
