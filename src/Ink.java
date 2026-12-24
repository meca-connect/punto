package mx.punto;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** One immutable (after lift) pen or cut stroke, in page coordinates. */
final class Ink {
    static { System.loadLibrary("punto"); }
    static native long sample(long prev, int x16, int y16, int pressure, int flags);
    static float x(long p) { return (p & 0xfffffL) / 16f; }
    static float y(long p) { return ((p >>> 20) & 0xfffffL) / 16f; }
    static float width(long p) { return (p >>> 40) / 8f; }

    static final float PEN_PAD=5.5f;
    final boolean cut;
    // A stroke's own small coordinate frame avoids precision loss far from home.
    final double originX,originY;
    final float scale;
    private long[] points;
    BitSet targets; // non-null for a whole-stroke eraser command
    static Ink erase(){
        Ink s=new Ink(true);s.targets=new BitSet();return s;
    }
    int size;
    float l = Float.MAX_VALUE, t = Float.MAX_VALUE, r, b;
    Ink(boolean cut) { this(cut,64,0,0,1); }
    Ink(boolean cut,Viewport v) { this(cut,64,v.left,v.top,1f/v.zoom); }
    private Ink(boolean cut,int capacity,double x,double y,float unit) {
        this.cut=cut; points=new long[capacity];originX=x;originY=y;scale=unit;
    }
    double left(){return originX+l*scale;}
    double top(){return originY+t*scale;}
    double right(){return originX+r*scale;}
    double bottom(){return originY+b*scale;}
    long at(int i) { return points[i]; }
    boolean input(float x, float y, float pressure, boolean end) {
        long prev = size == 0 ? 0 : points[size-1];
        long p = sample(prev, Math.round(x*16), Math.round(y*16),
                Math.round(pressure*1024), (cut ? 1 : 0) | (end ? 2 : 0));
        if (prev == p) return false;
        add(p);
        return true;
    }
    private void add(long p) {
        if (points.length == size) points = Arrays.copyOf(points, size * 2);
        points[size++] = p;
        float pad = cut ? 36f : PEN_PAD;
        l = Math.min(l, x(p)-pad); t = Math.min(t, y(p)-pad);
        r = Math.max(r, x(p)+pad); b = Math.max(b, y(p)+pad);
    }
    boolean overlaps(Ink a) { return left()<=a.right() && top()<=a.bottom() && right()>=a.left() && bottom()>=a.top(); }

    static final class Page {
        static final int PLAIN=0, DOTS=1, SQUARE=2;
        int grid = DOTS, cursor;
        final ArrayList<Ink> strokes = new ArrayList<>();
        final BitSet hidden=new BitSet();
        // Fresh notes have one fixed width. Retain older stroke frames for explicit jumps.
        double startX,startY,endX;
        private void includeFrame(Ink s){
            if(s.cut)return;
            // Older notes can have negative origins, far-right ink or saved zoom.
            startX=Math.min(startX,s.originX);
            startY=Math.min(startY,s.originY);
            endX=Math.max(endX,s.originX+Math.max(0,s.scale-1)*Paper.W);
        }
        void rebuild(){
            hidden.clear();
            startX=startY=endX=0;
            for(int i=0;i<strokes.size();i++){
                Ink s=strokes.get(i);
                includeFrame(s);
                if(i<cursor && s.targets!=null)hidden.or(s.targets);
            }
        }
        boolean shown(int i){return !hidden.get(i) && strokes.get(i).targets==null;}
        // Built once per eraser contact. The viewport cannot move during a pass.
        private int[] nearby=new int[0];
        private int nearbyCount;
        void prepareErase(Viewport v,float height){
            nearbyCount=0;
            for(int i=cursor-1;i>=0;i--){
                Ink s=strokes.get(i);
                if(s.cut || hidden.get(i) || !v.visible(s,height))continue;
                if(nearbyCount==nearby.length)nearby=Arrays.copyOf(nearby,Math.max(128,nearbyCount*2));
                nearby[nearbyCount++]=i;
            }
        }
        boolean eraseNearby(Ink pass,Viewport v,float ax,float ay,float bx,float by,float radius){
            boolean hit=false;
            for(int k=nearbyCount-1;k>=0;k--){
                int i=nearby[k];
                if(Vector.hit(strokes.get(i),v,ax,ay,bx,by,radius)){
                    hidden.set(i);pass.targets.set(i);hit=true;
                    nearby[k]=nearby[--nearbyCount];
                }
            }
            return hit;
        }
        void commit(Ink stroke) {
            if (stroke.targets==null ? stroke.size==0 : stroke.targets.isEmpty()) return;
            strokes.subList(cursor, strokes.size()).clear();
            if(stroke.targets!=null)hidden.or(stroke.targets);
            includeFrame(stroke);
            strokes.add(stroke); cursor++;
        }
        Ink undo() {
            if(cursor==0)return null;
            Ink a=strokes.get(--cursor);
            if(a.targets!=null)hidden.andNot(a.targets);
            return a;
        }
        Ink redo() {
            if(cursor>=strokes.size())return null;
            Ink a=strokes.get(cursor++);
            if(a.targets!=null)hidden.or(a.targets);
            return a;
        }
        Snapshot freeze() { return new Snapshot(grid, cursor, strokes.toArray(new Ink[0])); }
    }

    /** A completed page can be written while a new stroke is in progress. */
    static final class Snapshot {
        static final int OLD = 0x50554e01, HEADER = 0x50554e02;
        static final int MAX_RECORDS=200000, MAX_BYTES=64000000;
        final int grid, cursor;
        final Ink[] strokes;
        Snapshot(int grid, int cursor, Ink[] strokes) {
            this.grid=grid; this.cursor=cursor; this.strokes=strokes;
        }
        void write(OutputStream file) throws IOException {
            long bytes=20;
            for(Ink s:strokes)bytes+=s.targets==null?24L+8L*s.size:8L+4L*s.targets.cardinality();
            if(strokes.length>MAX_RECORDS || bytes>MAX_BYTES)throw new IOException("Note too large");
            CRC32 check = new CRC32();
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                    new CheckedOutputStream(file, check), 32768));
            out.writeInt(HEADER); out.writeInt(grid); out.writeInt(cursor); out.writeInt(strokes.length);
            for (Ink stroke : strokes) {
                if(stroke.targets!=null){
                    out.writeInt(0);out.writeInt(stroke.targets.cardinality());
                    for(int j=stroke.targets.nextSetBit(0);j>=0;j=stroke.targets.nextSetBit(j+1))out.writeInt(j);
                    continue;
                }
                out.writeInt(stroke.cut ? -stroke.size : stroke.size);
                out.writeDouble(stroke.originX);out.writeDouble(stroke.originY);
                out.writeFloat(stroke.scale);
                for (int i=0; i<stroke.size; i++) out.writeLong(stroke.at(i));
            }
            out.flush();
            out.writeInt((int)check.getValue()); out.flush();
        }
        static Page read(InputStream file, long bytes) throws IOException {
            CRC32 check = new CRC32();
            DataInputStream in = new DataInputStream(new CheckedInputStream(
                    new BufferedInputStream(file, 32768), check));
            int version=in.readInt();
            if (version!=HEADER && version!=OLD) throw new IOException("Unknown file version");
            Page page = new Page();
            page.grid=in.readInt(); page.cursor=in.readInt(); int count=in.readInt();
            if (page.grid<0 || page.grid>2 || page.cursor<0 || page.cursor>count ||
                    count>MAX_RECORDS || bytes<20 || bytes>MAX_BYTES) throw new IOException("Invalid page");
            long left=bytes-20;
            for(int i=0;i<count;i++) {
                int signed=in.readInt(), n=Math.abs(signed);
                if(signed==0 && version==HEADER){
                    int length=in.readInt();
                    left-=8L+4L*length;
                    if(length<=0 || length>i || left<0)throw new IOException("Invalid eraser");
                    Ink command=Ink.erase();
                    for(int j=0;j<length;j++){
                        int index=in.readInt();
                        if(index<0 || index>=i || page.strokes.get(index).cut || page.hidden.get(index))
                            throw new IOException("Bad eraser target");
                        command.targets.set(index);page.hidden.set(index);
                    }
                    page.strokes.add(command);continue;
                }
                left-=(version==OLD?4L:24L) + 8L*n;
                if (n<=0 || left<0) throw new IOException("Broken stroke");
                double x=0,y=0;float unit=1;
                if(version==HEADER){
                    x=in.readDouble();y=in.readDouble();unit=in.readFloat();
                    if(!(Math.abs(x)<=Viewport.LIMIT && Math.abs(y)<=Viewport.LIMIT &&
                       unit>=1f/Viewport.MAX && unit<=1f/Viewport.MIN))throw new IOException("Invalid stroke origin");
                }
                Ink s = new Ink(signed<0,n,x,y,unit);
                for(int j=0;j<n;j++) {
                    long p=in.readLong();
                    if (s.cut ? width(p)!=66 : (width(p)<2 || width(p)>5))
                        throw new IOException("Invalid nib");
                    s.add(p);
                }
                page.strokes.add(s);
            }
            int value=(int)check.getValue();
            if (left!=0 || in.readInt()!=value || in.read()!=-1) throw new IOException("Damaged page");
            page.rebuild();
            return page;
        }
    }
}
