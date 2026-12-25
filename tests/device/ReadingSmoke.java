package mx.punto;

import android.app.AlertDialog;
import android.graphics.*;
import android.text.*;
import android.widget.*;
import java.io.*;
import static mx.punto.PanelSmoke.ok;

final class ReadingSmoke {
    static Sketch.Preview[] previews(Spanned text){
        return text.getSpans(0,text.length(),Sketch.Preview.class);
    }
    static void ink()throws Exception{
        Ink.Page p=new Ink.Page();
        p.commit(Ink.typed("Typed only",12,15,100,100,-1));
        ok(!Sketch.present(p),"typed blocks stay text");
        Ink line=new Ink(false);line.input(20,700,1,false);line.input(400,700,1,true);
        p.commit(line);
        Ink erase=Ink.erase();erase.targets.set(1);p.commit(erase);
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        Sketch.write(out,p.freeze());
        ok(!Sketch.present(p)&&out.size()==0,"erased sketch absent");
        p.undo();
        ok(Sketch.present(p),"undo restores sketch");
        Sketch.write(out,p.freeze());
        String exported=out.toString("UTF-8"),prefix="data:image/png;base64,";
        int start=exported.indexOf(prefix)+prefix.length();
        byte[] bytes=android.util.Base64.decode(exported.substring(start,exported.indexOf(')',start)),0);
        Bitmap png=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        ok(png.getHeight()<100&&png.getPixel(180,png.getHeight()/2)==Color.BLACK&&
            png.getPixel(700,0)==Color.WHITE,"cropped light ink export");
        png.recycle();
        for(ScreenTheme theme:new ScreenTheme[]{ScreenTheme.LIGHT,ScreenTheme.DARK}){
            SpannableStringBuilder value=new SpannableStringBuilder();
            new Sketch(p).append(value,Paper.W,theme);
            Sketch.Preview preview=previews(value)[0];
            Bitmap bm=Bitmap.createBitmap(Paper.W,preview.height,Bitmap.Config.ARGB_8888);
            bm.eraseColor(theme.paper);
            preview.draw(new Canvas(bm),value,0,1,0,0,bm.getHeight(),bm.getHeight(),new Paint());
            ok(bm.getPixel(180,bm.getHeight()/2)==(theme.dark?Color.WHITE:Color.BLACK),"visible ink in both themes");
            bm.recycle();
        }
        p.redo();ok(!Sketch.present(p),"redo hides ink");
    }
    static void library(Notebook.Sheet sheet,Library library,Spanned rendered){
        ok(previews(rendered).length==2,"both sparse sketches in reader");
        int base=Reading.size(sheet,31);
        AlertDialog picker=Reading.choose(sheet,()->{});
        picker.getListView().performItemClick(null,4,4);
        TextView v=(TextView)library.documents.getAdapter().getView(0,null,library.documents);
        ok(v.getTextSize()==Reading.size(sheet,31)&&v.getTextSize()>=base*2-1&&
            previews((Spanned)v.getText())[0].width==previews(rendered)[0].width,"larger text keeps ink width");
        sheet.prefs.edit().remove("readingSize").apply();
        library.findButton.performClick();
        library.field.setText("REUNION");
        ok(library.documents.getCount()==1&&library.documents.getItemIdAtPosition(0)==2,"accent insensitive dates");
        library.field.setText("llamar a ana");
        ok(library.documents.getCount()==1,"search transcript");
        library.field.setText("nothing matching this");
        ok(library.documents.getCount()==0,"no matches");
        library.display(false);
        ok(library.field.getText().toString().equals("nothing matching this"),"retain query across tabs");
        library.field.setText(sheet.nameOf(2));
        library.display(true);
        ok(library.documents.getCount()==1,"title filter");
        library.findButton.performClick();
        ok(library.documents.getCount()==1,"clear search");
    }
}
