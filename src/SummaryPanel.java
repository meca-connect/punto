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
    PanelIcon updateButton,copyButton;
    boolean showAccount,transcriptOpen,transcriptOnly;
    TextView transcriptToggle,transcriptText;
    final HashSet<String> expanded=new HashSet<>();
    LinearLayout thread;
    ScrollView scroll;
    boolean busy,failed;
    volatile boolean disposed;
    SummaryPanel(Notebook a,Notebook.Sheet s){this(a,s,new PlanHttp());}
    SummaryPanel(Notebook a,Notebook.Sheet s,PlanHttp h){
        super(a,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        sheet=s;owner=a;http=h;
    }
    int px(int n){return Math.round(sheet.barScale*n);}
    TextView label(String value,int size,boolean bold){
        TextView v=new TextView(getContext());
        v.setText(value);v.setTextColor(Color.BLACK);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(size));
        v.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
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
        root.setBackgroundColor(Color.WHITE);
        top=new PanelBar(root,sheet,this::dismiss);
        if(transcriptOnly){
            top.icon(Paper.X[Paper.TRANSCRIPT],PanelIcon.Mark.TRANSCRIPT,this::dismiss);
            copyButton=top.icon(Paper.X[Paper.SUMMARY],PanelIcon.Mark.COPY,()->{
                String body=feed.document(id).optString("transcript");
                if(body.isEmpty())return;
                owner.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(sheet.nameOf(id),body));
                Toast.makeText(owner,"Transcript copied",Toast.LENGTH_SHORT).show();
            });
            copyButton.setContentDescription("Copy transcript");
        }
        updateButton=top.icon(Paper.X[Paper.ARCHIVE],PanelIcon.Mark.UPDATE,()->{
            if(busy||login==null)return;
            if(!PlanLogin.signedIn(login.vault.current()))accounts();
            else if(!feed.enabled(id))feed.unpause(id);
            else feed.refresh(id);
        });
        top.icon(Paper.X[Paper.PLUS],PanelIcon.Mark.MORE,this::options);
        scroll=new ScrollView(getContext());thread=new LinearLayout(getContext());
        thread.setOrientation(LinearLayout.VERTICAL);thread.setPadding(px(52),0,px(52),0);scroll.addView(thread);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout base=row(root,108);
        status=label("",29,false);status.setPadding(px(56),0,px(56),0);base.addView(status,new LinearLayout.LayoutParams(0,-1,7));
        status.setOnClickListener(v->{if(owner.wifi.warning())owner.wifi.settings();});
        setContentView(root);
        feed.listener=()->{if(!disposed)render(false);};
        render(true);
        work(transcriptOnly?message():"",()->{
            login=new PlanLogin(new PlanVault(owner),http);
            return "";
        });
    }
    void networkChanged(){
        if(status!=null&&!busy&&!disposed)status.setText(message());
    }
    String message(){
        if(login!=null&&!PlanLogin.signedIn(login.vault.current()))return transcriptOnly?"Connect ChatGPT to transcribe.":"Connect ChatGPT for automatic summaries.";
        String state=feed.statusFor(id);
        long last=feed.document(id).optLong("updated");
        if(last>0&&state.equals("Up to date.")){
            JSONObject doc=feed.document(id);
            String model=doc.optString("model");
            String usage=doc.has("inputTokens")?" · "+(doc.optLong("inputTokens")+doc.optLong("outputTokens"))+" tokens":"";
            return "Updated "+ActionFeed.time(last)+(model.isEmpty()?"":" · "+model)+usage;
        }
        return state;
    }
    void options(){
        boolean active=feed.enabled(id);
        new AlertDialog.Builder(getContext())
            .setItems(new String[]{"Markdown","History",active?"Pause this scroll":"Resume this scroll",
                "ChatGPT account","Plan usage","Wi-Fi","Save scroll","Share PDF",
                sheet.prefs.getBoolean("fingerErase",true)?"Disable finger erase":"Enable finger erase"},(d,i)->{
                switch(i){
                    case 0: archive(false);break;
                    case 1: archive(true);break;
                    case 2: if(active)feed.pause(id);else feed.unpause(id);break;
                    case 3: accounts();break;
                    case 4: browser("https://chatgpt.com/settings/usage");break;
                    case 5: owner.wifi.settings();break;
                    case 6: owner.saveScroll(false);break;
                    case 7: owner.saveScroll(true);break;
                    case 8: sheet.prefs.edit().putBoolean("fingerErase",!sheet.prefs.getBoolean("fingerErase",true)).apply();break;
                }
            }).show();
    }
    String text(){return feed.markdown(id);}
    Dialog preview;
    void archive(boolean history){
        String title=sheet.nameOf(id)+(history?" - History":"");
        String md=history?feed.historyMarkdown(id):text();
        Dialog reader=new Dialog(owner,android.R.style.Theme_Material_Light_NoActionBar_Fullscreen);
        preview=reader;
        LinearLayout root=new LinearLayout(reader.getContext());
        root.setBackgroundColor(Color.WHITE);root.setOrientation(LinearLayout.VERTICAL);
        PanelBar header=new PanelBar(root,sheet,reader::dismiss);
        header.heading(history?"History":"Markdown");
        header.icon(Paper.X[Paper.ARCHIVE],PanelIcon.Mark.COPY,()->{
            owner.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(ClipData.newPlainText(title,md));
            Toast.makeText(owner,"Markdown copied",Toast.LENGTH_SHORT).show();
        });
        header.icon(Paper.X[Paper.PLUS],PanelIcon.Mark.SAVE,()->owner.exportActions(title,md));
        ScrollView sc=new ScrollView(getContext());
        root.addView(sc,new LinearLayout.LayoutParams(-1,0,1));
        TextView raw=label("",31,false);
        raw.setText(Markdown.render(md,px(31)));raw.setLineSpacing(px(5),1);
        raw.setPadding(px(64),px(42),px(64),px(42));raw.setTypeface(Typeface.DEFAULT);
        raw.setTextIsSelectable(true);sc.addView(raw);
        reader.setContentView(root);reader.show();
    }
    @Override public void dismiss(){
        if(!disposed){
            disposed=true;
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
        TextView v=label(text,size,bold);
        v.setText(Markdown.render(text,px(size)));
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
        top.heading(transcriptOnly?"Transcript":sheet.nameOf(id));
        if(transcriptOnly){
            String body=doc.optString("transcript");
            copyButton.setEnabled(!body.isEmpty());
            transcriptText=null;
            if(!body.isEmpty())transcriptText=transcription(body);
            else if(!Double.isFinite(sheet.page.inkBottom()))block("Write on this scroll to transcribe it.",35,false);
            else if(login!=null&&!PlanLogin.signedIn(login.vault.current()))block("Connect ChatGPT to transcribe.",35,false);
            else if(!feed.enabled(id))block("Tap play to resume transcription.",35,false);
            else if(reading||feed.pending.contains(id)||feed.errors.containsKey(id))block(feed.statusFor(id),35,false);
            else if(login==null)block("Opening transcript…",35,false);
            else if(doc.has("transcript"))block("No handwriting recognized. Tap refresh to try again.",35,false);
            else block("Tap refresh to transcribe this scroll.",35,false);
            scroll.post(()->scroll.scrollTo(0,y));
            return;
        }
        if(!showAccount)feed.seen(id);
        section("Summary");
        String summary=feed.summary(doc);
        if(summary.isEmpty())summary=reading?"Reading handwriting…":!feed.enabled(id)?"Paused":
            "Circle key phrases. Star important tasks.";
        TextView para=block(summary,37,false);para.setLineSpacing(px(8),1);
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
        JSONArray marks=ActionPages.prioritized(doc.optJSONArray("highlights"));
        for(int i=0;i<marks.length();i++){
            JSONObject mark=marks.optJSONObject(i);
            TextView v=block((mark.optBoolean("starred")?"★   ":"○   ")+mark.optString("text"),35,true);
            v.setPadding(px(18),px(17),px(18),px(17));v.setMinHeight(px(86));
            v.setBackgroundColor(0xffeeeeee);v.setOnClickListener(view->visit(mark));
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
            box.setButtonTintList(android.content.res.ColorStateList.valueOf(Color.BLACK));
            box.setContentDescription(t.optString("text"));
            box.setOnCheckedChangeListener((v,on)->{feed.checked(id,t,on);render(false);});
            item.addView(box,px(92),px(104));
            TextView body=label((star?"★   ":"")+t.optString("text"),36,star);
            if(t.optBoolean("done")){
                body.setPaintFlags(body.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);
                body.setTextColor(0xff666666);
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

    TextView transcription(String text){
        TextView v=label(text,35,false);
        v.setLineSpacing(px(8),1);v.setTextIsSelectable(true);
        v.setPadding(px(16),px(transcriptOnly?42:12),px(16),px(30));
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
        GradientDrawable frame=new GradientDrawable();frame.setColor(Color.WHITE);frame.setStroke(px(2),0xff888888);
        card.setBackground(frame);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.setMargins(0,px(12),0,px(12));
        thread.addView(card,lp);
        TextView prompt=label("",35,true);prompt.setMinHeight(px(80));card.addView(prompt,-1,-2);
        TextView answer=label(reply.isEmpty()?"No reliable answer.":reply,33,false);
        if(!reply.isEmpty())answer.setText(Markdown.render(reply,px(33)));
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
                if(!failed&&!showAccount&&login!=null&&PlanLogin.signedIn(login.vault.current()))feed.opened(id,transcriptOnly);
                render(false);
                if(!text.isEmpty())status.setText(text);
                if(showAccount&&!failed){showAccount=false;accounts();}
            });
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
        names.add("Add ChatGPT account");
        if(vault.current()!=null && vault.current().has("access_token"))names.add("Sign out of active account");
        new AlertDialog.Builder(getContext()).setTitle(PlanLogin.label(vault.current()))
                .setItems(names.toArray(new String[0]),(d,i)->{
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
        new AlertDialog.Builder(getContext()).setTitle("Automatic summaries")
            .setMessage("Hitch Scroll sends images of active writing to OpenAI on your ChatGPT plan, including typed text and off-screen handwriting. Scrolling down, tapping refresh or pausing for five seconds after an edit can trigger transcription and summaries. Use the three-dot menu to pause a scroll.")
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
