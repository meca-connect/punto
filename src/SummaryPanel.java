package mx.punto;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;
import static mx.punto.PlanHttp.*;

final class SummaryPanel extends Dialog {
    private static final ExecutorService WORK=ActionFeed.WORK;
    final Notebook owner;
    final Notebook.Sheet sheet;
    final PlanHttp http;
    PlanLogin login;
    TextView status;
    PanelBar top;
    PanelIcon updateButton;
    boolean showAccount,transcriptOpen;
    TextView transcriptToggle,transcriptText;
    final HashSet<String> expanded=new HashSet<>();
    LinearLayout thread;
    ScrollView scroll;
    boolean busy,failed;
    volatile boolean disposed;
    SummaryPanel(Notebook a,Notebook.Sheet s){this(a,s,new PlanHttp());}
    SummaryPanel(Notebook a,Notebook.Sheet s,PlanHttp h){
        super(a,s.theme.dialog);
        sheet=s;owner=a;http=h;
    }
    int px(int n){return Math.round(sheet.barScale*n);}
    TextView label(String value,int size,boolean bold){
        TextView v=new TextView(getContext());
        v.setText(value);v.setTextColor(sheet.theme.ink);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(size));
        v.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    TextView reading(String value,int base,boolean bold){
        TextView v=label(value,base,bold);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,Reading.size(sheet,base));
        return v;
    }
    LinearLayout row(LinearLayout parent,int height){
        LinearLayout l=new LinearLayout(getContext());l.setGravity(Gravity.CENTER_VERTICAL);
        parent.addView(l,-1,px(height));return l;
    }
    void browser(String uri){
        try{owner.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(uri)));}
        catch(ActivityNotFoundException e){status.setText("Browser unavailable.");}
    }
    private ActionFeed feed;
    private int id;
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        feed=owner.actions;id=sheet.current;
        LinearLayout root=new LinearLayout(getContext());root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(sheet.theme.paper);
        top=new PanelBar(root,sheet,this::dismiss);
        top.icon(350,PanelIcon.Mark.SIZE,()->Reading.choose(sheet,()->render(false)));
        updateButton=top.icon(Paper.X[Paper.ARCHIVE],PanelIcon.Mark.UPDATE,()->{
            if(busy||login==null)return;
            if(!PlanLogin.signedIn(login.vault.current()))accounts();
            else if(!feed.enabled(id))feed.unpause(id);
            else feed.refresh(id);
        });
        top.icon(Paper.X[Paper.PLUS],PanelIcon.Mark.MORE,this::options);
        LinearLayout body=new TurningBody(root,sheet).content;
        scroll=new ScrollView(getContext());thread=new LinearLayout(getContext());
        thread.setOrientation(LinearLayout.VERTICAL);thread.setPadding(px(52),0,px(52),0);scroll.addView(thread);
        body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout base=row(body,108);
        status=label("",29,false);status.setPadding(px(56),0,px(56),0);base.addView(status,new LinearLayout.LayoutParams(0,-1,7));
        status.setOnClickListener(v->{if(owner.wifi.warning())owner.wifi.settings();});
        setContentView(root);
        feed.listener=()->{if(!disposed)render(false);};
        render(true);
        work("",()->{
            login=new PlanLogin(new PlanVault(owner),http);
            return "";
        });
    }
    void networkChanged(){
        if(status!=null&&!busy&&!disposed)status.setText(message());
    }
    String message(){
        if(login!=null&&!PlanLogin.signedIn(login.vault.current()))return "Connect ChatGPT for automatic summaries.";
        String state=feed.statusFor(id);
        long last=feed.document(id).optLong("updated");
        if(last>0&&state.equals("Up to date.")){
            JSONObject doc=feed.document(id);
            String model=doc.optString("model");
            if(doc.optBoolean("fallback"))model+=" · first read kept";
            String usage=doc.has("inputTokens")?" · "+(doc.optLong("inputTokens")+doc.optLong("outputTokens"))+" tokens":"";
            return "Updated "+ActionFeed.time(last)+(model.isEmpty()?"":" · "+model)+usage;
        }
        return state;
    }
    void options(){
        boolean active=feed.enabled(id);
        new AlertDialog.Builder(getContext(),sheet.theme.alert)
            .setItems(new String[]{"Markdown","History",active?"Pause this scroll":"Resume this scroll",
                "Models","ChatGPT account","Plan usage","Wi-Fi","Save scroll","Share PDF",
                sheet.prefs.getBoolean("fingerErase",true)?"Disable finger erase":"Enable finger erase"},(d,i)->{
                switch(i){
                    case 0: archive(false);break;
                    case 1: archive(true);break;
                    case 2: if(active)feed.pause(id);else feed.unpause(id);break;
                    case 3: models();break;
                    case 4: accounts();break;
                    case 5: browser("https://chatgpt.com/settings/usage");break;
                    case 6: owner.wifi.settings();break;
                    case 7: owner.saveScroll(false);break;
                    case 8: owner.saveScroll(true);break;
                    case 9: sheet.prefs.edit().putBoolean("fingerErase",!sheet.prefs.getBoolean("fingerErase",true)).apply();break;
                }
            }).show();
    }
    String text(){return feed.markdown(id);}
    private Sketch original;
    private Sketch original(){
        if(original==null&&sheet.current==id&&!sheet.readError)original=new Sketch(sheet.page);
        return original;
    }
    Dialog preview;
    void archive(boolean history){
        String title=sheet.nameOf(id)+(history?" - History":"");
        String md=history?feed.historyMarkdown(id):text();
        Dialog reader=new Dialog(owner,sheet.theme.dialog);
        preview=reader;
        LinearLayout root=new LinearLayout(reader.getContext());
        root.setBackgroundColor(sheet.theme.paper);root.setOrientation(LinearLayout.VERTICAL);
        PanelBar header=new PanelBar(root,sheet,reader::dismiss);
        header.heading(history?"History":"Markdown");
        header.icon(Paper.X[Paper.ARCHIVE],PanelIcon.Mark.COPY,()->{
            owner.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(title,md));
            Toast.makeText(owner,"Markdown copied",Toast.LENGTH_SHORT).show();
        });
        header.icon(Paper.X[Paper.PLUS],PanelIcon.Mark.SAVE,()->owner.exportActions(title,md,
            history||sheet.readError||sheet.current!=id?null:sheet.page.freeze()));
        ScrollView sc=new ScrollView(getContext());
        new TurningBody(root,sheet).content.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        TextView raw=label("",31,false);
        Sketch drawing=history?null:original();
        Reading.bind(raw,sheet,md,drawing);raw.setLineSpacing(px(5),1);
        header.icon(350,PanelIcon.Mark.SIZE,()->Reading.choose(sheet,()->{
            Layout before=raw.getLayout();
            int line=before.getLineForVertical(sc.getScrollY()-raw.getPaddingTop());
            int offset=before.getLineStart(line);
            Reading.bind(raw,sheet,md,drawing);
            sc.post(()->{
                Layout after=raw.getLayout();
                if(after!=null)sc.scrollTo(0,after.getLineTop(after.getLineForOffset(offset)));
            });
            render(false);
        }));
        raw.setPadding(px(64),px(42),px(64),px(42));raw.setTypeface(Typeface.DEFAULT);
        raw.setTextIsSelectable(true);sc.addView(raw);
        reader.setContentView(root);reader.show();
    }
    @Override public void dismiss(){
        if(!disposed){
            disposed=true;
            if(picker!=null)picker.dismiss();
            if(preview!=null)preview.dismiss();
            if(feed!=null)feed.listener=null;
            http.close();if(login!=null)login.cancel();
        }
        super.dismiss();
    }
    void visit(JSONObject t){
        if(sheet.trashed(id)||sheet.readError)return;
        dismiss();
        sheet.camera.navigate(sheet.page,t.optDouble("x"),t.optDouble("y"));
        sheet.remember();sheet.redraw();
    }
    TextView block(String text,int size,boolean bold){
        TextView v=reading(text,size,bold);
        v.setText(Markdown.render(text,Reading.size(sheet,size),sheet.theme,px(1240)));
        v.setPadding(px(10),px(bold?32:12),px(12),px(10));
        thread.addView(v,-1,-2);return v;
    }
    void section(String heading){block(heading,40,true);}
    void render(boolean reset){
        int y=reset?0:scroll.getScrollY();
        thread.removeAllViews();
        JSONObject doc=feed.document(id);
        boolean reading=feed.processing==id;
        if(!busy)status.setText(message());
        updateButton.show(login!=null&&!PlanLogin.signedIn(login.vault.current())?PanelIcon.Mark.CONNECT:
            !feed.enabled(id)?PanelIcon.Mark.RESUME:reading?PanelIcon.Mark.READING:PanelIcon.Mark.UPDATE);
        updateButton.setEnabled(!busy&&!reading&&!sheet.readError);
        top.heading(sheet.nameOf(id));
        if(!showAccount)feed.seen(id);
        section("Summary");
        String summary=feed.summary(doc);
        if(summary.isEmpty())summary=reading?"Reading handwriting…":!feed.enabled(id)?"Paused":
            "Circle key phrases. Star important tasks.";
        TextView para=block(summary,37,false);para.setLineSpacing(px(8),1);
        if(Diagram.present(doc)){
            SpannableStringBuilder diagrams=new SpannableStringBuilder();
            DiagramSpan.append(diagrams,doc,Reading.size(sheet,31),px(1250));
            TextView drawing=label("",31,false);drawing.setText(diagrams);
            drawing.setGravity(Gravity.CENTER_HORIZONTAL);
            thread.addView(drawing,-1,-2);
        }
        transcriptToggle=transcriptText=null;
        String transcript=doc.optString("transcript");
        if(!transcript.isEmpty()){
            transcriptToggle=block("",36,true);transcriptToggle.setMinHeight(px(94));
            transcriptText=transcription(transcript);
            transcriptToggle.setOnClickListener(v->{transcriptOpen=!transcriptOpen;showTranscript();});
            showTranscript();
        }else if(!reading&&doc.has("updated")&&!doc.has("transcript")){
            block("Refresh to transcribe handwriting.",30,false);
        }
        if(sheet.current==id&&!sheet.readError&&Sketch.present(sheet.page))inkSection();
        JSONArray marks=ActionPages.prioritized(doc.optJSONArray("highlights"));
        for(int i=0;i<marks.length();i++){
            JSONObject mark=marks.optJSONObject(i);
            TextView v=block((mark.optBoolean("starred")?"★   ":"○   ")+mark.optString("text"),35,true);
            v.setPadding(px(18),px(17),px(18),px(17));v.setMinHeight(px(86));
            v.setBackgroundColor(sheet.theme.shade);v.setOnClickListener(view->visit(mark));
        }
        JSONArray insights=doc.optJSONArray("insights");
        if(insights!=null&&insights.length()>0){
            section("Insights");
            for(int i=0;i<insights.length();i++){
                JSONObject insight=insights.optJSONObject(i);
                block("- "+insight.optString("text"),34,false).setOnClickListener(v->visit(insight));
            }
        }
        JSONArray dates=doc.optJSONArray("dates");
        if(dates!=null&&dates.length()>0){
            section("Dates");
            for(int i=0;i<dates.length();i++){
                JSONObject date=dates.optJSONObject(i);
                block("- "+date.optString("text"),34,false).setOnClickListener(v->visit(date));
            }
        }
        JSONArray items=ActionPages.prioritized(doc.optJSONArray("tasks"));
        section("Action items");
        if(items.length()==0)block("No action items yet.",34,false);
        for(int i=0;i<items.length();i++){
            JSONObject t=items.optJSONObject(i);
            boolean star=t.optBoolean("starred");
            LinearLayout item=new LinearLayout(getContext());item.setGravity(Gravity.CENTER_VERTICAL);
            CheckBox box=new CheckBox(getContext());box.setChecked(t.optBoolean("done"));
            box.setButtonTintList(android.content.res.ColorStateList.valueOf(sheet.theme.ink));
            box.setContentDescription(t.optString("text"));
            box.setOnCheckedChangeListener((v,on)->{feed.checked(id,t,on);render(false);});
            item.addView(box,px(92),px(104));
            TextView body=reading((star?"★   ":"")+t.optString("text"),36,star);
            if(t.optBoolean("done")){
                body.setPaintFlags(body.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
                body.setTextColor(sheet.theme.muted);
            }
            body.setPadding(px(10),px(17),px(10),px(17));body.setMinHeight(px(96));
            body.setOnClickListener(v->visit(t));
            item.addView(body,new LinearLayout.LayoutParams(0,-2,1));thread.addView(item,-1,-2);
        }
        JSONArray questions=doc.optJSONArray("questions");
        if(questions!=null&&questions.length()>0){
            section("Questions");
            for(int i=0;i<questions.length();i++)card(questions.optJSONObject(i));
        }
        scroll.post(()->scroll.scrollTo(0,y));
    }
    private boolean inkOpen;
    private void inkSection(){
        TextView toggle=block("",36,true);toggle.setMinHeight(px(94));
        TextView drawing=label("",31,false);
        thread.addView(drawing,-1,-2);
        Runnable show=()->{
            toggle.setText(inkOpen?"−  Original ink":"+  Original ink");
            if(inkOpen&&drawing.length()==0)Reading.bind(drawing,sheet,"",original());
            drawing.setVisibility(inkOpen?View.VISIBLE:View.GONE);
        };
        toggle.setOnClickListener(v->{inkOpen=!inkOpen;show.run();});show.run();
    }

    TextView transcription(String text){
        TextView v=reading(text,35,false);
        v.setLineSpacing(px(8),1);v.setTextIsSelectable(true);
        v.setPadding(px(16),px(12),px(16),px(30));
        thread.addView(v,-1,-2);
        return v;
    }
    void showTranscript(){
        transcriptToggle.setText(transcriptOpen?"−  Transcript":"+  Transcript");
        transcriptText.setVisibility(transcriptOpen?View.VISIBLE:View.GONE);
    }
    void card(JSONObject q){
        if(q==null)return;
        String text=q.optString("q"),reply=q.optString("answer");
        LinearLayout card=new LinearLayout(getContext());card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(px(26),px(12),px(26),px(12));
        GradientDrawable frame=new GradientDrawable();frame.setColor(sheet.theme.paper);frame.setStroke(px(2),0xff888888);
        card.setBackground(frame);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,px(12),0,px(12));
        thread.addView(card,lp);
        TextView prompt=reading("",35,true);prompt.setMinHeight(px(80));card.addView(prompt,-1,-2);
        TextView answer=reading(reply.isEmpty()?"No reliable answer.":reply,33,false);
        if(!reply.isEmpty())answer.setText(Markdown.render(reply,Reading.size(sheet,33),sheet.theme,px(1170)));
        answer.setPadding(px(48),0,0,px(20));answer.setTextIsSelectable(true);card.addView(answer,-1,-2);
        Runnable refresh=()->{
            boolean open=expanded.contains(text);
            prompt.setText((open?"−  ":"+  ")+text);
            answer.setVisibility(open?View.VISIBLE:View.GONE);
        };
        prompt.setOnClickListener(v->{if(!expanded.add(text))expanded.remove(text);refresh.run();});
        if(q.has("x"))prompt.setOnLongClickListener(v->{visit(q);return true;});
        refresh.run();
    }
    private void work(String message,Callable<String> job){
        work(message,job,null);
    }
    private void work(String message,Callable<String> job,Runnable onSuccess){
        if(busy||disposed)return;
        busy=true;status.setText(message);updateButton.setEnabled(false);
        WORK.execute(()->{
            String result;boolean error=true;
            try{result=job.call();error=false;}
            catch(Problem e){result=e.getMessage();}
            catch(java.net.SocketTimeoutException e){result="Timed out. Check Wi-Fi and try again.";}
            catch(java.io.IOException e){result="Connection interrupted. Check Wi-Fi and try again.";}
            catch(Exception e){result="Could not complete this step ("+e.getClass().getSimpleName()+").";}
            final String text=result;
            final boolean unsuccessful=error;
            owner.runOnUiThread(()->{
                if(disposed)return;
                failed=unsuccessful;busy=false;
                if(onSuccess==null&&!failed&&!showAccount&&login!=null&&PlanLogin.signedIn(login.vault.current()))feed.opened(id);
                render(false);
                if(!text.isEmpty())status.setText(text);
                if(!failed&&onSuccess!=null)onSuccess.run();
                if(showAccount&&!failed){showAccount=false;accounts();}
            });
        });
    }
    ModelPicker picker;
    void models(){
        if(busy||login==null)return;
        if(!PlanLogin.signedIn(login.vault.current())){accounts();return;}
        if(!online())return;
        work("Loading models…",()->{
            login=new PlanLogin(new PlanVault(owner),http);
            ModelPolicy p=login.models(true);
            check(!p.available.isEmpty(),"No compatible models listed for this account.");
            return "";
        },()->{
            String client=login.vault.selected;
            picker=new ModelPicker(sheet,PlanLogin.policy(login.vault.current()),choices->
                work("Saving models…",()->{
                    PlanLogin current=new PlanLogin(new PlanVault(owner),http);
                    current.saveModels(client,choices);
                    login=current;
                    return "Models saved for the next read.";
                },()->{}));
            picker.show();
        });
    }
    private void accounts(){
        if(busy||login==null)return;
        PlanVault vault=login.vault;
        ArrayList<String> names=new ArrayList<>(),ids=new ArrayList<>();
        Iterator<String> keys=vault.accounts.keys();
        while(keys.hasNext()){
            String id=keys.next();
            names.add("Sign in · "+PlanLogin.label(vault.accounts.optJSONObject(id)));ids.add(id);
        }
        if(ids.isEmpty()){signIn(null);return;}
        boolean connected=PlanLogin.signedIn(vault.current());
        if(connected)names.add(0,"Models");
        names.add("Add ChatGPT account");
        if(vault.current()!=null && vault.current().has("access_token"))names.add("Sign out of active account");
        new AlertDialog.Builder(getContext(),sheet.theme.alert).setTitle(PlanLogin.label(vault.current()))
                .setItems(names.toArray(new String[0]),(d,i)->{
                    if(connected){
                        if(i==0){models();return;}
                        i--;
                    }
                    if(i<=ids.size())signIn(i==ids.size()?null:ids.get(i));
                    else work("Signing out…",()->login.logout()?"Signed out.":
                        "Signed out locally. Remote revocation unconfirmed. Check ChatGPT settings.");
                }).show();
    }
    boolean online(){
        owner.wifi.refresh();
        if(!http.offline(owner.wifi))return true;
        status.setText(owner.wifi.label()+". Tap here to connect.");
        return false;
    }
    void signIn(String prior){
        if(!online())return;
        new AlertDialog.Builder(getContext(),sheet.theme.alert).setTitle("Automatic summaries")
            .setMessage("Hitch Scroll sends images of active writing to OpenAI on your ChatGPT plan, including typed text and off-screen handwriting. The router can request one specialist read of the same images, using more plan allowance. Change models in More → Models. Scrolling down, tapping refresh or pausing for five seconds after an edit can trigger transcription and summaries. Use the three-dot menu to pause a scroll.")
            .setNegativeButton("Cancel",null).setPositiveButton("Connect",(d,w)->authorize(prior)).show();
    }
    void authorize(String prior){
        work("Finish signing in in your browser, then return to Hitch Scroll.",()->{
            login.login(prior,u->owner.runOnUiThread(()->{
                if(disposed)return;
                try{owner.startActivity(new Intent(Intent.ACTION_VIEW,u));}
                catch(ActivityNotFoundException e){login.cancel();}
            }));
            return "Automatic summaries on.";
        });
    }
}
