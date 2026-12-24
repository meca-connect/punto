package mx.punto;

import android.app.AlertDialog;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.widget.EditText;
import java.util.*;

/** A single quiet text tool. Pen input never opens the keyboard. */
final class Typing {
    final Notebook.Sheet sheet;
    AlertDialog editor;
    EditText field;
    long lastTap=-1000;
    float lastX,lastY;
    Typing(Notebook.Sheet s){sheet=s;}
    static StaticLayout layout(String value,int width){
        TextPaint paint=new TextPaint(Paint.ANTI_ALIAS_FLAG);
        paint.setTextSize(40);paint.setColor(Paper.BLACK);
        return StaticLayout.Builder.obtain(value,0,value.length(),paint,width)
            .setIncludePad(false).setLineSpacing(8,1).build();
    }
    boolean tap(float x,float y,long now){
        double left=sheet.camera.docX(x),top=sheet.camera.docY(y);
        for(int i=sheet.page.cursor-1;i>=0;i--){
            Ink ink=sheet.page.strokes.get(i);
            if(ink.text!=null&&sheet.page.shown(i)&&left>=ink.left()&&left<=ink.right()&&
                    top>=ink.top()&&top<=ink.bottom()){
                lastTap=-1000;edit(i,ink.originX,ink.originY,ink.text);return true;
            }
        }
        if(now-lastTap<=ViewConfiguration.getDoubleTapTimeout()&&Math.abs(lastX-x)<48&&Math.abs(lastY-y)<48){
            lastTap=-1000;edit(-1,left,top,"");return true;
        }
        lastX=x;lastY=y;lastTap=now;return false;
    }
    boolean key(KeyEvent e){
        if(editor!=null||sheet.live!=null||sheet.tracking||sheet.readError||e.isCtrlPressed()||e.isAltPressed()
                ||e.isMetaPressed()||!e.isPrintingKey())return false;
        int code=e.getUnicodeChar();
        if(!Character.isValidCodePoint(code)||code<32)return false;
        double y=Math.max(sheet.camera.top+50,sheet.page.inkBottom()+30);
        edit(-1,sheet.camera.left+112,Math.min(y,sheet.camera.top+sheet.art.visibleHeight-120),
            new String(Character.toChars(code)));
        return true;
    }
    void edit(int index,double left,double top,String initial){
        if(editor!=null||sheet.readError)return;
        int id=sheet.current;
        double x=index<0?Math.max(104,Math.min(left-sheet.camera.left,Paper.W-440))+sheet.camera.left:left;
        double y=index<0&&sheet.titleBox.enabled?Math.max(268,top):top;
        int width=index<0?(int)(sheet.camera.left+Paper.W-80-x):(int)Ink.x(sheet.page.strokes.get(index).at(1));
        AlertDialog.Builder builder=new AlertDialog.Builder(sheet.getContext(),sheet.theme.alert);
        EditText input=field=new EditText(builder.getContext());
        input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,40*sheet.barScale);
        input.setTextColor(sheet.theme.ink);input.setHint("Type here");
        input.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)});
        input.setMinLines(2);input.setMaxLines(7);input.setText(initial);input.setSelection(input.length());
        builder.setView(input)
            .setNegativeButton("Cancel",null).setPositiveButton("Save",(d,w)->{
                String value=input.getText().toString();
                if(sheet.current!=id||value.equals(initial)||value.trim().isEmpty())return;
                int height=layout(value,width).getHeight();
                sheet.page.commit(Ink.typed(value,x,y,width,height,index));
                sheet.changed(index>=0);sheet.redraw();sheet.flush();
            });
        if(index>=0)builder.setNeutralButton("Delete",(d,w)->{
            if(sheet.current!=id)return;
            Ink cut=Ink.erase();cut.targets.set(index);sheet.page.commit(cut);
            sheet.changed(true);sheet.redraw();sheet.flush();
        });
        editor=builder.create();editor.setOnDismissListener(d->{editor=null;field=null;});
        input.setOnKeyListener((v,k,e)->{
            if(k!=KeyEvent.KEYCODE_ENTER||!e.isCtrlPressed())return false;
            if(e.getAction()==KeyEvent.ACTION_DOWN)editor.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
            return true;
        });
        editor.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE|
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        input.requestFocus();editor.show();
    }
    static String markdown(Ink.Page page){
        ArrayList<Ink> blocks=new ArrayList<>();
        for(int i=0;i<page.cursor;i++){
            Ink s=page.strokes.get(i);
            if(s.text!=null&&page.shown(i))blocks.add(s);
        }
        blocks.sort(Comparator.comparingDouble(Ink::top).thenComparingDouble(Ink::left));
        StringBuilder body=new StringBuilder();
        for(Ink s:blocks)body.append(s.text).append("\n\n");
        return body.toString();
    }
}
