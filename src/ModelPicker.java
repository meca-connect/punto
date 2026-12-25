package mx.punto;

import android.app.AlertDialog;
import android.content.*;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.Consumer;

/** Edit a copy. Only Save changes the active account's next read. */
final class ModelPicker {
    final Notebook.Sheet sheet;
    final ModelPolicy policy;
    final AlertDialog dialog;
    AlertDialog menu;
    final TextView[] values=new TextView[3];
    int px(int n){return Math.round(sheet.barScale*n);}
    ModelPicker(Notebook.Sheet sheet,ModelPolicy policy,Consumer<String[]> save){
        this.sheet=sheet;this.policy=policy;
        AlertDialog.Builder b=new AlertDialog.Builder(sheet.getContext(),sheet.theme.alert);
        Context context=b.getContext();
        ScrollView scroll=new ScrollView(context);
        LinearLayout content=new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);content.setPadding(px(46),px(16),px(46),px(10));
        scroll.addView(content);
        for(int i=0;i<values.length;i++){
            final int role=i;
            TextView row=values[i]=new TextView(context);
            row.setMinHeight(px(138));row.setGravity(Gravity.CENTER_VERTICAL);
            row.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(34));
            row.setTextColor(sheet.theme.ink);row.setFocusable(true);
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setOnClickListener(v->select(role));
            content.addView(row,-1,-2);
            View line=new View(context);line.setBackgroundColor(sheet.theme.muted);content.addView(line,-1,1);
        }
        TextView hint=new TextView(context);hint.setPadding(0,px(24),0,0);
        hint.setTextSize(TypedValue.COMPLEX_UNIT_PX,px(28));hint.setTextColor(sheet.theme.muted);
        hint.setText("The router reads first. One specialist may read the same images again. "+
            "Choose Off for both to use one pass. Some models may not accept images.");
        content.addView(hint,-1,-2);
        dialog=b.setTitle("Models").setView(scroll).setNegativeButton("Cancel",null)
            .setNeutralButton("Defaults",null)
            .setPositiveButton("Save",(d,w)->save.accept(policy.selected.clone())).create();
    }
    void show(){
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->{
            System.arraycopy(ModelPolicy.DEFAULTS,0,policy.selected,0,values.length);
            refresh();
        });
        refresh();
    }
    void dismiss(){
        if(menu!=null)menu.dismiss();
        dialog.dismiss();
    }
    private void refresh(){
        for(int i=0;i<values.length;i++){
            String id=policy.selected[i];
            String label=id.isEmpty()?"Off":id+(!policy.usable(i)?" · unavailable":
                i!=0&&id.equals(policy.selected[0])?" · same as router":"");
            android.text.SpannableStringBuilder text=new android.text.SpannableStringBuilder(ModelPolicy.LABELS[i]);
            text.setSpan(new android.text.style.StyleSpan(Typeface.BOLD),0,text.length(),android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            values[i].setText(text.append("   ›\n").append(label));
        }
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setEnabled(policy.usable(ModelPolicy.ROUTER));
    }
    private void select(int role){
        ArrayList<String> options=new ArrayList<>(policy.available);
        if(role!=ModelPolicy.ROUTER)options.add(0,"");
        String[] labels=options.toArray(new String[0]);
        if(role!=ModelPolicy.ROUTER)labels[0]="Off";
        menu=new AlertDialog.Builder(sheet.getContext(),sheet.theme.alert).setTitle(ModelPolicy.LABELS[role])
            .setSingleChoiceItems(labels,options.indexOf(policy.selected[role]),(d,i)->{
                policy.selected[role]=options.get(i);
                d.dismiss();refresh();
            }).setNegativeButton("Cancel",null).show();
    }
}
