package mx.punto;

import android.app.AlertDialog;
import android.text.*;
import android.util.TypedValue;
import android.widget.TextView;

/** One local type scale across the document views. Keep controls and artwork fixed. */
final class Reading {
    private static final int[] SIZES={100,125,150,175,200};
    private static int index(Notebook.Sheet s){
        int n=s.prefs.getInt("readingSize",0);
        return n>=0&&n<SIZES.length?n:0;
    }
    static int size(Notebook.Sheet s,int base){
        return Math.round(s.barScale*base*SIZES[index(s)]/100f);
    }
    static AlertDialog choose(Notebook.Sheet s,Runnable refresh){
        String[] labels=new String[SIZES.length];
        for(int i=0;i<labels.length;i++)labels[i]=SIZES[i]+"%";
        return new AlertDialog.Builder(s.getContext(),s.theme.alert).setTitle("Reading size")
            .setSingleChoiceItems(labels,index(s),(d,i)->{
                d.dismiss();
                if(i==index(s))return;
                s.prefs.edit().putInt("readingSize",i).apply();
                refresh.run();
            }).show();
    }
    static void bind(TextView v,Notebook.Sheet s,String md,Sketch ink){
        int size=size(s,31),width=Math.round(s.barScale*1240);
        v.setTextSize(TypedValue.COMPLEX_UNIT_PX,size);
        SpannableStringBuilder out=Markdown.render(md,size,s.theme,width);
        if(ink!=null)ink.append(out,width,s.theme);
        v.setText(out);
    }
}
