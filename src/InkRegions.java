package mx.punto;

import java.io.*;
import java.util.*;
import java.util.zip.*;

/** One note per update. Visit occupied regions only, irrespective of the current viewport. */
class InkRegions {
    static final int W=Paper.W,H=1748,DX=W-140,DY=H-140;
    static final class Area {
        final double x,y;
        Area(double x,double y){this.x=x;this.y=y;}
    }
    final Ink.Page page;
    final List<Area> areas=new ArrayList<>();
    InkRegions(Ink.Page p){
        page=p;
        double left=Double.MAX_VALUE,top=Double.MAX_VALUE;
        for(int i=0;i<p.cursor;i++){
            Ink s=p.strokes.get(i);
            if(!p.shown(i)||s.cut)continue;
            left=Math.min(left,s.left()-32);top=Math.min(top,s.top()-32);
        }
        TreeMap<Long,TreeSet<Long>> rows=new TreeMap<>();
        for(int i=0;i<p.cursor;i++){
            Ink s=p.strokes.get(i);
            if(!p.shown(i)||s.cut)continue;
            long x0=(long)((s.left()-left)/DX),x1=(long)((s.right()-left)/DX);
            long y0=(long)((s.top()-top)/DY),y1=(long)((s.bottom()-top)/DY);
            for(long y=y0;y<=y1;y++){
                TreeSet<Long> line=rows.computeIfAbsent(y,key->new TreeSet<>());
                for(long x=x0;x<=x1;x++)line.add(x);
            }
        }
        for(Map.Entry<Long,TreeSet<Long>> row:rows.entrySet())
            for(long col:row.getValue())areas.add(new Area(left+col*DX-70,top+row.getKey()*DY-70));
    }
    /** In the overlap, prefer the region with more margin around the last pen point. */
    int focus(){
        for(int i=page.cursor-1;i>=0;i--){
            Ink s=page.strokes.get(i);
            if(!page.shown(i)||s.cut)continue;
            long point=s.at(s.size-1);
            double x=s.originX+Ink.x(point)*s.scale,y=s.originY+Ink.y(point)*s.scale;
            int best=-1;double bestMargin=-1;
            for(int j=0;j<areas.size();j++){
                Area a=areas.get(j);
                double edge=Math.min(Math.min(x-a.x,a.x+W-x),Math.min(y-a.y,a.y+H-y));
                if(edge>=0 && edge>bestMargin){best=j;bestMargin=edge;}
            }
            return best;
        }
        return -1;
    }
    static String revision(Ink.Page p)throws IOException{
        CRC32 sums=new CRC32();
        DataOutputStream bytes=new DataOutputStream(new BufferedOutputStream(new CheckedOutputStream(
            new OutputStream(){public void write(int v){}public void write(byte[] b,int off,int n){}},sums)));
        for(int i=0;i<p.cursor;i++){
            Ink s=p.strokes.get(i);if(!p.shown(i))continue;
            bytes.writeDouble(s.originX);bytes.writeDouble(s.originY);bytes.writeFloat(s.scale);
            if(s.text!=null){bytes.writeInt(Integer.MIN_VALUE);bytes.writeUTF(s.text);}
            bytes.writeInt(s.cut?-s.size:s.size);
            for(int j=0;j<s.size;j++)bytes.writeLong(s.at(j));
        }
        bytes.flush();return Long.toHexString(sums.getValue());
    }
}
