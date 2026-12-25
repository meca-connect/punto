package mx.punto;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** A portable set, with no absolute paths or grants stored in either file. */
final class ScrollFiles {
    static String link(String markdown,String name){
        return markdown+"\n[Open scroll](./"+Uri.encode(name).replace("(","%28").replace(")","%29")+")\n";
    }
    static String available(Set<String> used,String title){
        String base=title;
        for(int i=2;used.contains(base+".pun")||used.contains(base+".md")||used.contains(base+".pdf");i++)base=title+" ("+i+")";
        return base;
    }
    static void verify(ContentResolver resolver,Uri uri,String name)throws IOException{
        if(uri==null)throw new IOException("No document");
        try(Cursor c=resolver.query(uri,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c==null||!c.moveToFirst()||!name.equals(c.getString(0)))throw new IOException("Unexpected file name");
        }
    }
    static String write(ContentResolver r,Uri tree,String title,Ink.Snapshot ink,String md)throws IOException{
        String id=DocumentsContract.getTreeDocumentId(tree);
        Uri dir=DocumentsContract.buildDocumentUriUsingTree(tree,id);
        Uri files=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);
        Set<String> used=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try(Cursor c=r.query(files,new String[]{Document.COLUMN_DISPLAY_NAME},null,null,null)){
            if(c==null)throw new IOException("Cannot list folder");
            while(c.moveToNext())if(!c.isNull(0))used.add(c.getString(0));
        }
        String base=available(used,title),paper=base+".pun",text=base+".md";
        Uri a=null,b=null,pdf=null;
        try{
            a=DocumentsContract.createDocument(r,dir,"application/octet-stream",paper);
            verify(r,a,paper);
            b=DocumentsContract.createDocument(r,dir,"text/markdown",text);
            verify(r,b,text);
            pdf=DocumentsContract.createDocument(r,dir,"application/pdf",base+".pdf");
            verify(r,pdf,base+".pdf");
            try(OutputStream out=r.openOutputStream(pdf,"w")){ScrollPdf.write(out,title,ink);}
            String linked=link(md,paper)+"\n[View PDF](./"+Uri.encode(base).replace("(","%28").replace(")","%29")+".pdf)\n";
            try(OutputStream out=r.openOutputStream(b,"w")){
                out.write(linked.getBytes(UTF_8));
                Sketch.write(out,ink);
            }
            try(OutputStream out=r.openOutputStream(a,"w")){ink.write(out,text);}
            return base;
        }catch(IOException|RuntimeException failure){
            for(Uri u:new Uri[]{a,b,pdf})if(u!=null)try{DocumentsContract.deleteDocument(r,u);}catch(Exception ignored){}
            throw failure;
        }
    }
}
