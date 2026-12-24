package mx.punto;

import android.content.*;
import android.os.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;
import static mx.punto.PlanHttp.*;

/** One local document per note, with automatic updates after edits. */
class ActionFeed {
    static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    final Notebook owner;
    final Notebook.Sheet sheet;
    final SharedPreferences prefs;
    final Handler main=new Handler(Looper.getMainLooper());
    final HashMap<Integer,JSONObject> documents=new HashMap<>();
    final HashMap<Integer,Integer> versions=new HashMap<>();
    final Runnable update=this::start;
    final UpdateQueue pending=new UpdateQueue();
    final LinkedHashMap<Integer,String> errors=new LinkedHashMap<>();
    final LinkedHashSet<Integer> repeat=new LinkedHashSet<>();
    boolean awake,busy,dead;
    int processing;
    volatile PlanHttp transport;
    volatile boolean superseded;
    Runnable listener;
    String status="";
    ActionFeed(Notebook a,Notebook.Sheet s){
        owner=a;sheet=s;prefs=store(a);
    }
    static SharedPreferences store(Context a){return a.getSharedPreferences("action.document",Context.MODE_PRIVATE);}
    boolean enabled(int id){return !sheet.trashed(id)&&!prefs.getBoolean("paused."+id,false);}
    String account(){return owner.getSharedPreferences("punto.signin",Context.MODE_PRIVATE).getString("selected","");}
    boolean track(int id){
        if(!enabled(id))return false;
        if(!prefs.getBoolean("track."+id,false)){
            String client=prefs.getString("account."+id,account());
            if(client.isEmpty())return false;
            prefs.edit().putBoolean("track."+id,true).putString("account."+id,client).apply();
        }
        return true;
    }
    void pause(int id){
        removed(id);prefs.edit().putBoolean("paused."+id,true).apply();notifyView();
    }
    void unpause(int id){
        prefs.edit().remove("paused."+id).apply();
        refresh(id);notifyView();
    }
    JSONObject document(int id){
        if(!documents.containsKey(id)){
            try{documents.put(id,new JSONObject(prefs.getString("result."+id,"{}")));}
            catch(JSONException e){status="A saved section could not be read.";return new JSONObject();}
        }
        return documents.get(id);
    }
    String title(int id){
        String local=prefs.getString("typedTitle."+id,"");
        return local.isEmpty()?prefs.getString("title."+id,""):local;
    }
    int insightCount(int id){
        JSONArray a=document(id).optJSONArray("insights");
        return a==null?0:a.length();
    }
    boolean unread(int id){return prefs.getBoolean("unread."+id,false);}
    void seen(int id){
        if(!unread(id))return;
        prefs.edit().putBoolean("unread."+id,false).apply();
        if(id==sheet.current)sheet.details();
    }
    static String fingerprint(String text){
        try{
            byte[] b=java.security.MessageDigest.getInstance("SHA-256").digest(
                ActionPages.norm(text).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return android.util.Base64.encodeToString(b,android.util.Base64.NO_WRAP);
        }catch(java.security.NoSuchAlgorithmException unavailable){throw new AssertionError(unavailable);}
    }
    static Set<String> keys(JSONObject doc){
        Set<String> result=new HashSet<>();
        JSONArray list=doc.optJSONArray("insights");
        if(list!=null)for(int i=0;i<list.length();i++){
            JSONObject entry=list.optJSONObject(i);
            if(entry!=null)result.add(fingerprint(entry.optString("evidence",entry.optString("text"))));
        }
        return result;
    }
    String typed(int id){return prefs.getString("typed."+id,"");}
    void typed(int id,Ink.Page page){
        if(sheet.readError)return;
        String value=Typing.markdown(page);
        if(value.equals(typed(id)))return;
        String title="";
        for(String line:value.split("\n")){
            String explicit=ActionPages.explicitTitle(line);
            if(!explicit.isEmpty())title=explicit;
        }
        String prior=prefs.getString("typedTitle."+id,"");
        if(!title.isEmpty()&&!title.equals(prior))sheet.prefs.edit().remove("name."+id).apply();
        prefs.edit().putString("typed."+id,value).putString("typedTitle."+id,title).apply();
        if(!prior.equals(title)&&id==sheet.current)sheet.details();
        sync(id);
    }
    void sync(int id){
        if(!sheet.trashed(id)&&!(sheet.current==id&&sheet.readError))sheet.disk.markdown(id,ScrollFiles.link(markdown(id),sheet.disk.path(id).getName()));
    }
    void save(int id,JSONObject doc){
        documents.put(id,doc);
        prefs.edit().putString("result."+id,doc.toString()).apply();sync(id);
    }
    JSONArray history(int id){
        try{
            String saved=prefs.getString("history."+id,null);
            if(saved!=null)return new JSONArray(saved);
            // 0.5 retained just the last reply and calculation, without question text or position.
            JSONObject old=document(id);
            JSONArray log=new JSONArray();
            if(!old.has("model")&&!old.has("anchorX")){
                String previous=(old.optString("calculation")+" "+old.optString("reply")).trim();
                if(!previous.isEmpty())log.put(new JSONObject().put("q","Previous result")
                    .put("answer",previous).put("time",old.optLong("updated")));
            }
            return log;
        }catch(JSONException e){
            errors.put(id,"Could not read History. The saved copy is unchanged.");
            return new JSONArray();
        }
    }
    // Save the previous document only when content changes. History stays local.
    void saveScan(int id,JSONObject doc)throws Exception{
        SharedPreferences.Editor edit=prefs.edit();
        JSONObject previous=document(id);
        String old=body(previous);
        if(previous.has("updated")&&!old.equals(body(doc))&&hasContent(previous)){
            int index=prefs.getInt("count."+id,0);
            edit.putString("snapshot."+id+"."+index,"## "+time(previous.optLong("updated"))+"\n\n"+old)
                .putInt("count."+id,index+1);
        }
        if(!prefs.contains("history."+id)){
            JSONArray legacy=history(id);
            check(!errors.containsKey(id),"History unavailable.");
            edit.putString("history."+id,legacy.toString());
        }
        Set<String> fresh=keys(doc),prior=keys(previous);
        prior.addAll(prefs.getStringSet("seenBefore."+id,Collections.emptySet()));
        Set<String> checks=prefs.getStringSet("checks."+id,Collections.emptySet());
        JSONArray tasks=doc.optJSONArray("tasks");
        if(!checks.isEmpty()&&tasks!=null)for(int i=0;i<tasks.length();i++){
            JSONObject t=tasks.getJSONObject(i);
            if(checks.contains(fingerprint(t.optString("evidence"))))t.put("done",true);
        }
        edit.remove("checks."+id).remove("seenBefore."+id);
        boolean notify=!fresh.isEmpty()&&(unread(id)||!prior.containsAll(fresh));
        if(doc.optBoolean("explicitTitle")&&!doc.optString("title").equals(prefs.getString("written."+id,""))){
            sheet.prefs.edit().remove("name."+id).apply();
            edit.putString("written."+id,doc.optString("title"));
        }else if(!doc.optBoolean("explicitTitle"))edit.remove("written."+id);
        edit.putString("title."+id,doc.optString("title")).putBoolean("unread."+id,notify)
            .putString("result."+id,doc.toString()).apply();
        documents.put(id,doc);sync(id);
        if(id==sheet.current)sheet.details();
    }
    boolean hasContent(JSONObject doc){
        if(!doc.optString("summary").isEmpty()||!doc.optString("transcript").isEmpty())return true;
        for(String field:new String[]{"tasks","questions","insights","highlights","dates"}){
            JSONArray a=doc.optJSONArray(field);if(a!=null&&a.length()>0)return true;
        }
        return false;
    }
    static String time(long value){
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.ROOT).format(new Date(value));
    }
    String historyMarkdown(int id){
        StringBuilder md=new StringBuilder("# ").append(sheet.nameOf(id)).append(" · History\n");
        for(int i=prefs.getInt("count."+id,0)-1;i>=0;i--)
            md.append('\n').append(prefs.getString("snapshot."+id+"."+i,""));
        JSONArray log=history(id);
        for(int i=log.length()-1;i>=0;i--){
            JSONObject entry=log.optJSONObject(i);
            md.append("\n## ").append(time(entry.optLong("time"))).append("\n\n")
                .append(entry.optString("q")).append("\n\n> ")
                .append(entry.optString("answer")).append('\n');
        }
        String kept=prefs.getString("kept."+id,"");
        if(!kept.isEmpty())md.append("\n## Saved results\n\n").append(kept).append('\n');
        return md.toString();
    }
    void checked(int id,JSONObject task,boolean done){
        try{task.put("done",done);save(id,document(id));}
        catch(JSONException ignored){}
    }
    void notifyView(){if(listener!=null)listener.run();}
    private long now(){return SystemClock.uptimeMillis();}
    void resume(){
        awake=true;
        for(int id=1;id<=sheet.total;id++)
            if(enabled(id)&&prefs.getBoolean("track."+id,false))pending.add(id,now());
        schedule(2500);
    }
    void sleep(){
        awake=false;main.removeCallbacks(update);
        if(busy&&transport!=null){
            versions.put(processing,versions.getOrDefault(processing,0)+1);
            transport.close();
        }
    }
    void close(){dead=true;sleep();if(transport!=null)transport.close();}
    void schedule(long delay){
        main.removeCallbacks(update);
        if(awake&&!dead&&!busy&&!pending.isEmpty())
            main.postDelayed(update,Math.max(delay,pending.delay(now())));
    }
    void connectivity(){
        if(awake&&!owner.wifi.offline()){
            for(int id:errors.keySet())if(enabled(id))pending.add(id,now());
            schedule(1500);
        }
    }
    void edited(int id){
        if(!track(id))return;
        if(processing==id){
            superseded=true;
            if(transport!=null&&transport.readingInk)transport.close();
        }
        versions.put(id,versions.getOrDefault(id,0)+1);
        errors.remove(id);pending.edit(id,now(),UpdateQueue.PAUSE);schedule(0);
    }
    void removed(int id){
        versions.put(id,versions.getOrDefault(id,0)+1);
        pending.remove(id);repeat.remove(id);errors.remove(id);
        if(processing==id&&transport!=null)transport.close();
    }
    // Erasure invalidates the current derived document even while paused or offline.
    // A discarded result must never be appended to the archive by the next refresh.
    void erased(int id,Ink.Page page){
        removed(id);
        JSONObject old=document(id);
        boolean empty=!Double.isFinite(page.inkBottom());
        if(empty)prefs.edit().remove("checks."+id).remove("seenBefore."+id).remove("written."+id).apply();
        if(!old.has("updated")&&!hasContent(old)&&!prefs.contains("title."+id))return;
        if(!empty){
            Set<String> checked=new HashSet<>();
            JSONArray items=old.optJSONArray("tasks");
            if(items!=null)for(int i=0;i<items.length();i++){
                JSONObject t=items.optJSONObject(i);
                if(t!=null&&t.optBoolean("done")&&!t.optBoolean("struck"))checked.add(fingerprint(t.optString("evidence")));
            }
            prefs.edit().putStringSet("checks."+id,checked).putStringSet("seenBefore."+id,keys(old)).apply();
        }
        documents.remove(id);
        prefs.edit().remove("result."+id).remove("title."+id).remove("unread."+id).apply();
        sync(id);sheet.details();notifyView();
    }
    void purge(int id){
        unsubscribe(id);documents.remove(id);
        SharedPreferences.Editor edit=prefs.edit();
        for(int i=0;i<prefs.getInt("count."+id,0);i++)edit.remove("snapshot."+id+"."+i);
        for(String field:new String[]{"checks","seenBefore","typedTitle","typed","count","title","written","unread","paused","result","history","kept","table","hide"})
            edit.remove(field+"."+id);
        edit.apply();
    }
    void unsubscribe(int id){
        removed(id);
        prefs.edit().remove("track."+id).remove("include."+id).remove("fast."+id).remove("live."+id).remove("account."+id).apply();
        status="";
    }
    void opened(int id,boolean transcript){
        if(sheet.readError||sheet.page.cursor==0||!track(id))return;
        JSONObject doc=document(id);
        boolean missing=transcript&&!doc.has("transcript");
        if(processing==id){
            // A background revision check may have started before T was pressed.
            if(missing&&doc.has("revision")&&!repeat.contains(id)){
                repeat.add(id);
                pending.now(id,now());
            }
            return;
        }
        if(missing&&doc.has("revision"))repeat.add(id);
        if(missing||pending.contains(id)||!doc.has("summary")){
            pending.now(id,now());notifyView();start();
        }
    }
    // A completed downward gesture advances this scroll's deadline, including offline.
    // Normal revision checks avoid resending unchanged writing on the next swipe.
    void descended(int id){
        if(dead||sheet.readError||id!=sheet.current||!enabled(id)||!Double.isFinite(sheet.page.inkBottom()))return;
        if((processing==id&&!superseded)||!track(id))return;
        JSONObject last=document(id);
        if(last.has("revision")&&!last.has("transcript"))repeat.add(id);
        pending.now(id,now());errors.remove(id);schedule(0);
    }
    void refresh(int id){
        if(sheet.readError||!track(id)||processing==id)return;
        pending.now(id,now());repeat.add(id);errors.remove(id);notifyView();start();
    }
    String statusFor(int id){
        if(!enabled(id))return "Automatic updates off";
        if(processing==id)return "Reading handwriting…";
        if(errors.containsKey(id))return errors.get(id);
        if(pending.contains(id))return owner.wifi.offline()?"Offline. Waiting for Wi-Fi.":"Update pending…";
        return document(id).has("updated")?"Up to date.":"Ready";
    }
    void start(){
        if(dead||!awake||busy)return;
        main.removeCallbacks(update);
        while(!pending.isEmpty()&&!enabled(pending.next()))removed(pending.next());
        if(pending.isEmpty()){status="Up to date.";notifyView();return;}
        if(pending.delay(now())>0){schedule(0);return;}
        if(sheet.live!=null || sheet.moving){schedule(1000);return;}
        PlanHttp h=createTransport();
        if(h.offline(owner.wifi)){
            status="Offline. Updates will resume when connected.";notifyView();return;
        }
        int id=pending.next();pending.remove(id);errors.remove(id);
        // An interrupted backfill still needs a read even if the ink revision matches.
        boolean force=repeat.contains(id);
        sheet.flush();busy=true;processing=id;transport=h;superseded=false;
        int version=versions.getOrDefault(id,0);
        String client=prefs.getString("account."+id,"");
        status="Updating "+sheet.nameOf(id)+"…";notifyView();
        WORK.execute(()->{
            long began=SystemClock.elapsedRealtime();
            JSONObject result=null;
            String error=null;
            try{
                Ink.Page p=sheet.disk.open(id,false);
                String revision=ActionPages.revision(p)+".summary";
                JSONObject last=new JSONObject(prefs.getString("result."+id,"{}"));
                if(force||!revision.equals(last.optString("revision"))){
                    ActionPages scan=new ActionPages(p,sheet.prefs.getBoolean("box."+id,false));
                    JSONObject doc=ActionPages.blank();
                    if(!scan.areas.isEmpty()){
                        PlanVault vault=new PlanVault(owner);
                        check(client.equals(vault.selected)&&PlanLogin.signedIn(vault.current()),
                            "Reconnect the original account for this scroll.");
                        PlanLogin login=new PlanLogin(vault,h);
                        long inputTokens=0,outputTokens=0;
                        boolean measured=true;
                        for(int i=0;i<scan.areas.size();i+=8){
                            check(!h.closed && !superseded && enabled(id),"Update stopped.");
                            String token=login.access();
                            int end=Math.min(scan.areas.size(),i+8);
                            String body=scan.payload(i,end,login.model());
                            doc.put("model",login.model());
                            check(!h.closed && !superseded && enabled(id),"Update stopped.");
                            h.readingInk=true;
                            try{
                                check(!superseded,"Update stopped.");
                                h.lastUsage=null;
                                scan.append(doc,h.request(RESPONSES,body,token),i,end);
                                JSONObject usage=h.lastUsage;
                                if(usage==null||usage.optLong("input_tokens",-1)<0||usage.optLong("output_tokens",-1)<0)
                                    measured=false;
                                else{
                                    inputTokens+=usage.getLong("input_tokens");
                                    outputTokens+=usage.getLong("output_tokens");
                                }
                            }finally{h.readingInk=false;}
                        }
                        if(measured)doc.put("inputTokens",inputTokens).put("outputTokens",outputTokens);
                    }
                    result=doc.put("revision",revision).put("updated",System.currentTimeMillis())
                        .put("scanMs",SystemClock.elapsedRealtime()-began);
                }
            }catch(Problem e){error=e.getMessage();}
             catch(JSONException e){error="Could not read the action list. Previous version kept.";}
             catch(Exception e){error="Update failed. Check Wi-Fi and try Update now.";}
            final JSONObject answer=result;final String reason=error;
            main.post(()->complete(id,version,answer,reason));
        });
    }
    PlanHttp createTransport(){return new PlanHttp();}
    private void complete(int id,int version,JSONObject result,String error){
        busy=false;processing=0;transport=null;
        if(dead)return;
        if(enabled(id)&&versions.getOrDefault(id,0)==version){
            if(error!=null)errors.put(id,error);
            else if(result!=null){
                try{
                    JSONObject old=document(id);
                    ActionPages.carryChecks(old.has("tasks")?old:null,result);
                    saveScan(id,result);
                    repeat.remove(id);
                }catch(Exception e){errors.put(id,"Could not update this section.");}
            }
        }
        status=pending.isEmpty()?"Up to date.":"Waiting for edits to settle.";
        if(!errors.isEmpty()){
            int first=errors.keySet().iterator().next();
            status=sheet.nameOf(first)+" · "+errors.get(first);
        }
        notifyView();
        schedule(300);
    }
    String summary(JSONObject doc){
        if(doc.has("summary"))return doc.optString("summary");
        JSONArray legacy=doc.optJSONArray("insights");
        StringBuilder out=new StringBuilder();
        if(legacy!=null)for(int i=0;i<legacy.length();i++)
            out.append(legacy.optJSONObject(i).optString("text")).append(' ');
        return out.toString().trim();
    }
    String body(JSONObject doc){
        StringBuilder out=new StringBuilder("## Summary\n\n").append(summary(doc)).append("\n");
        JSONArray marks=ActionPages.prioritized(doc.optJSONArray("highlights"));
        for(int i=0;i<marks.length();i++){
            JSONObject mark=marks.optJSONObject(i);
            out.append("\n> **").append(mark.optBoolean("starred")?"★ ":"○ ").append(mark.optString("text")).append("**\n");
        }
        JSONArray insights=doc.optJSONArray("insights");
        if(insights!=null&&insights.length()>0){
            out.append("\n## Insights\n\n");
            for(int i=0;i<insights.length();i++)
                out.append("- ").append(insights.optJSONObject(i).optString("text")).append('\n');
        }
        JSONArray dates=doc.optJSONArray("dates");
        if(dates!=null&&dates.length()>0){
            out.append("\n## Dates\n\n");
            for(int i=0;i<dates.length();i++)out.append("- ").append(dates.optJSONObject(i).optString("text")).append('\n');
        }
        out.append("\n## Action items\n\n");
        JSONArray items=ActionPages.prioritized(doc.optJSONArray("tasks"));
        if(items!=null)for(int i=0;i<items.length();i++){
            JSONObject t=items.optJSONObject(i);
            out.append(t.optBoolean("done")?"- [x] ":"- [ ] ").append(t.optBoolean("starred")?"★ ":"").append(t.optString("text")).append('\n');
        }
        JSONArray questions=doc.optJSONArray("questions");
        if(questions!=null&&questions.length()>0){
            out.append("\n## Questions\n");
            for(int i=0;i<questions.length();i++){
                JSONObject q=questions.optJSONObject(i);
                out.append("\n### ").append(q.optString("q")).append("\n\n").append(q.optString("answer")).append('\n');
            }
        }
        String transcript=doc.optString("transcript");
        if(!transcript.isEmpty())out.append("\n## Transcript\n\n").append(transcript).append('\n');
        return out.toString();
    }
    String markdown(int id){
        if(sheet.trashed(id))return "";
        String text=typed(id);
        return "# "+sheet.nameOf(id)+"\n\n"+text+(hasContent(document(id))||text.isEmpty()?body(document(id)):"");
    }
}
