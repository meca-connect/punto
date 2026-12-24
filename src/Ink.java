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
    String text;
    int replaces=-1;
    static Ink typed(String value,double left,double top,int width,int height,int prior){
        Ink s=new Ink(false,2,left,top,1);
        s.text=value;s.replaces=prior;
        // Two corners define text bounds for navigation and hit testing.
        s.add(16L<<40);
        s.add((16L<<40)|((long)height<<24)|((long)width<<4));
        return s;
    }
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
        String markdownRef="";
        final ArrayList<Ink> strokes = new ArrayList<>();
        final BitSet hidden=new BitSet();
        // Fresh notes have one fixed width. Retain older stroke frames for explicit jumps.
        double startX,startY,endX;
        // Extend in O(1) on pen lift. Only edits that can shrink the range require a rescan.
        private double bottom=Double.NEGATIVE_INFINITY;
        private boolean recalc;
        double inkBottom(){
            if(recalc){
                bottom=Double.NEGATIVE_INFINITY;
                for(int i=0;i<cursor;i++){
                    Ink s=strokes.get(i);
                    if(shown(i)&&!s.cut)bottom=Math.max(bottom,s.bottom());
                }
                recalc=false;
            }
            return bottom;
        }
        double limit(float height){return Math.max(startY,inkBottom()-height*.5);}
        double clamp(double y,float height){return Math.min(limit(height),Math.max(startY,y));}
        private void includeFrame(Ink s){
            if(s.cut||s.text!=null)return;
            // Older notes can have negative origins, far-right ink or saved zoom.
            startX=Math.min(startX,s.originX);
            startY=Math.min(startY,s.originY);
            endX=Math.max(endX,s.originX+Math.max(0,s.scale-1)*Paper.W);
        }
        void rebuild(){
            hidden.clear();recalc=true;indexed=0;
            startX=startY=endX=0;
            for(int i=0;i<strokes.size();i++){
                Ink s=strokes.get(i);
                includeFrame(s);
                if(i<cursor && s.replaces>=0)hidden.set(s.replaces);
                if(i<cursor && s.targets!=null)hidden.or(s.targets);
            }
        }
        boolean shown(int i){return !hidden.get(i) && strokes.get(i).targets==null;}
        // Conservative Y bounds in paint order. Include hidden strokes so undo
        // and redo can reuse the ranges. Only branch edits truncate the index.
        static final int BLOCK=32;
        private double[] bounds=new double[0];
        private int indexed;
        boolean intersects(int first,double y0,double y1){
            while(indexed<cursor){
                int k=2*(indexed/BLOCK);
                if(k==bounds.length)bounds=Arrays.copyOf(bounds,Math.max(16,k*2));
                if(indexed%BLOCK==0){
                    bounds[k]=Double.POSITIVE_INFINITY;
                    bounds[k+1]=Double.NEGATIVE_INFINITY;
                }
                Ink s=strokes.get(indexed++);
                if(s.targets==null){
                    bounds[k]=Math.min(bounds[k],s.top());
                    bounds[k+1]=Math.max(bounds[k+1],s.bottom());
                }
            }
            int k=2*(first/BLOCK);
            return bounds[k]<=y1&&bounds[k+1]>=y0;
        }
        // Each visible stroke belongs to one row. Expand the row's bounds for
        // tall strokes that cross many rows. The viewport stays fixed during a pass.
        private static final class Row {
            int[] ids=new int[16];
            int count;
            float top,bottom;
            void add(int id,float t,float b){
                if(count==ids.length)ids=Arrays.copyOf(ids,count*2);
                top=count==0?t:Math.min(top,t);
                bottom=count==0?b:Math.max(bottom,b);
                ids[count++]=id;
            }
        }
        private final Row[] rows=new Row[16];
        void prepareErase(Viewport v,float height){
            for(Row row:rows)if(row!=null)row.count=0;
            for(int first=0;first<cursor;first+=BLOCK){
                if(!intersects(first,v.top,v.docY(height)))continue;
                int end=Math.min(cursor,first+BLOCK);
                for(int i=first;i<end;i++){
                    Ink s=strokes.get(i);
                    if(s.cut||s.text!=null||hidden.get(i)||!v.visible(s,height))continue;
                    float t=v.y(s.top());
                    int k=Math.max(0,Math.min(rows.length-1,(int)(t*rows.length/height)));
                    if(rows[k]==null)rows[k]=new Row();
                    rows[k].add(i,t,v.y(s.bottom()));
                }
            }
        }
        boolean eraseNearby(Ink pass,Viewport v,float ax,float ay,float bx,float by,float radius){
            return eraseNearby(pass,v,ax,ay,bx,by,radius,null);
        }
        boolean eraseNearby(Ink pass,Viewport v,float ax,float ay,float bx,float by,float radius,
                            java.util.function.Consumer<Ink> removed){
            boolean hit=false;
            float top=Math.min(ay,by)-radius,bottom=Math.max(ay,by)+radius;
            for(Row row:rows){
                if(row==null||row.count==0||row.bottom<top||row.top>bottom)continue;
                for(int k=row.count-1;k>=0;k--){
                    int i=row.ids[k];
                    Ink s=strokes.get(i);
                    if(Vector.hit(s,v,ax,ay,bx,by,radius)){
                        hidden.set(i);pass.targets.set(i);hit=true;
                        row.ids[k]=row.ids[--row.count];
                        if(removed!=null)removed.accept(s);
                    }
                }
            }
            return hit;
        }
        void commit(Ink stroke) {
            if (stroke.targets==null ? stroke.size==0 : stroke.targets.isEmpty()) return;
            if(cursor<strokes.size()){
                strokes.subList(cursor, strokes.size()).clear();
                indexed=Math.min(indexed,cursor-cursor%BLOCK);
            }
            if(stroke.replaces>=0){hidden.set(stroke.replaces);recalc=true;}
            if(stroke.targets!=null)hidden.or(stroke.targets);
            includeFrame(stroke);
            strokes.add(stroke); cursor++;
            if(stroke.cut)recalc=true;
            else bottom=Math.max(bottom,stroke.bottom());
        }
        Ink undo() {
            if(cursor==0)return null;
            Ink a=strokes.get(--cursor);recalc=true;
            if(a.replaces>=0)hidden.clear(a.replaces);
            if(a.targets!=null)hidden.andNot(a.targets);
            return a;
        }
        Ink redo() {
            if(cursor>=strokes.size())return null;
            Ink a=strokes.get(cursor++);recalc=true;
            if(a.replaces>=0)hidden.set(a.replaces);
            if(a.targets!=null)hidden.or(a.targets);
            return a;
        }
        Snapshot freeze() { return new Snapshot(grid, cursor, strokes.toArray(new Ink[0])); }
    }

    /** A completed page can be written while a new stroke is in progress. */
    static final class Snapshot {
        static final int OLD = 0x50554e01, HEADER = 0x50554e02, LINKED=0x50554e03;
        static final int MAX_RECORDS=200000, MAX_BYTES=64000000;
        final int grid, cursor;
        final Ink[] strokes;
        Snapshot(int grid, int cursor, Ink[] strokes) {
            this.grid=grid; this.cursor=cursor; this.strokes=strokes;
        }
        static boolean validRef(String name){
            return name.endsWith(".md")&&name.length()>3&&!name.matches(".*[/\\\\:\\p{Cntrl}].*")
                &&name.indexOf('\n')<0&&name.indexOf('\r')<0;
        }
        void write(OutputStream file) throws IOException {write(file,"");}
        void write(OutputStream file,String reference) throws IOException {
            byte[] ref=reference.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            if(ref.length>255||(ref.length>0&&!validRef(reference)))throw new IOException("Invalid Markdown reference");
            long bytes=20+(ref.length==0?0:ref.length+1);
            for(Ink s:strokes){
                if(s.text!=null){
                    if(ref.length==0)throw new IOException("Typed blocks require a Markdown reference");
                    bytes+=36L+s.text.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                }else bytes+=s.targets==null?24L+8L*s.size:8L+4L*s.targets.cardinality();
            }
            if(strokes.length>MAX_RECORDS || bytes>MAX_BYTES)throw new IOException("Note too large");
            CRC32 check = new CRC32();
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(
                    new CheckedOutputStream(file, check), 32768));
            out.writeInt(ref.length==0?HEADER:LINKED); out.writeInt(grid); out.writeInt(cursor); out.writeInt(strokes.length);
            for (Ink stroke : strokes) {
                if(stroke.text!=null){
                    byte[] data=stroke.text.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    out.writeInt(Integer.MIN_VALUE);out.writeInt(stroke.replaces);
                    out.writeDouble(stroke.originX);out.writeDouble(stroke.originY);
                    out.writeInt((int)x(stroke.at(1)));out.writeInt((int)y(stroke.at(1)));
                    out.writeInt(data.length);out.write(data);continue;
                }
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
            if(ref.length>0){out.writeByte(ref.length);out.write(ref);}
            out.flush();
            out.writeInt((int)check.getValue()); out.flush();
        }
        static Page read(InputStream file, long bytes) throws IOException {
            CRC32 check = new CRC32();
            DataInputStream in = new DataInputStream(new CheckedInputStream(
                    new BufferedInputStream(file, 32768), check));
            int version=in.readInt();
            if (version!=HEADER && version!=OLD && version!=LINKED) throw new IOException("Unknown file version");
            Page page = new Page();
            page.grid=in.readInt(); page.cursor=in.readInt(); int count=in.readInt();
            if (page.grid<0 || page.grid>2 || page.cursor<0 || page.cursor>count ||
                    count>MAX_RECORDS || bytes<20 || bytes>MAX_BYTES) throw new IOException("Invalid page");
            long left=bytes-20;
            for(int i=0;i<count;i++) {
                int signed=in.readInt(), n=Math.abs(signed);
                if(signed==Integer.MIN_VALUE&&version==LINKED){
                    int prior=in.readInt();double x=in.readDouble(),y=in.readDouble();
                    int w=in.readInt(),h=in.readInt(),length=in.readInt();
                    left-=36L+length;
                    if(left<0||length<1||length>8192||prior< -1||prior>=i||
                        (prior>=0&&(page.hidden.get(prior)||page.strokes.get(prior).text==null))||
                        !(Math.abs(x)<=Viewport.LIMIT&&Math.abs(y)<=Viewport.LIMIT)||w<1||w>Paper.W||h<1||h>65000)
                        throw new IOException("Invalid text block");
                    byte[] data=new byte[length];in.readFully(data);
                    String value=new String(data,java.nio.charset.StandardCharsets.UTF_8);
                    if(!Arrays.equals(data,value.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                        throw new IOException("Invalid text encoding");
                    if(prior>=0)page.hidden.set(prior);
                    page.strokes.add(Ink.typed(value,x,y,w,h,prior));continue;
                }
                if(signed==0 && version!=OLD){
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
                if(version!=OLD){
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
            if(version==LINKED){
                int size=in.readUnsignedByte();
                if(left!=1+size)throw new IOException("Broken Markdown reference");
                byte[] data=new byte[size];in.readFully(data);left=0;
                page.markdownRef=new String(data,java.nio.charset.StandardCharsets.UTF_8);
                if(!validRef(page.markdownRef)||!java.util.Arrays.equals(data,page.markdownRef.getBytes(java.nio.charset.StandardCharsets.UTF_8)))
                    throw new IOException("Invalid Markdown reference");
            }
            int value=(int)check.getValue();
            if (left!=0 || in.readInt()!=value || in.read()!=-1) throw new IOException("Damaged page");
            page.rebuild();
            return page;
        }
    }
}
