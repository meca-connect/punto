package mx.punto;

import android.net.Uri;
import android.util.Log;
import android.view.View;
import org.json.*;
import java.io.*;
import java.util.*;
import static mx.punto.PlanHttp.*;

final class PanelSmoke {
    final Notebook.Sheet sheet;
    final Notebook a;
    SummaryPanel panel;
    final Stub stub=new Stub();
    final ActionFeed feed;
    int rounds;
    static void ok(boolean b,String why){if(!b)throw new AssertionError(why);}
    static final class Stub extends PlanHttp {
        boolean disconnected=true,failOnce;
        volatile int requests, singleNotes, wideNotes;
        @Override boolean offline(WifiStatus wifi){return disconnected;}
        @Override String request(String url,String body,String access)throws Exception{
            if(CATALOG.equals(url))return "{\"models\":[{\"slug\":\"gpt-6.3-astra\",\"visibility\":\"list\"},{\"slug\":\"gpt-6-luna\",\"visibility\":\"list\"},{\"slug\":\"gpt-5.4-mini\",\"visibility\":\"list\"}]}";
            ok(RESPONSES.equals(url) && "testing".equals(access),"unexpected request");
            JSONObject data=new JSONObject(body);
            ok(!data.getBoolean("store") && data.getBoolean("stream"),"privacy");
            ok(ModelPolicy.LUNA.equals(data.getString("model"))&&"none".equals(data.getJSONObject("reasoning").getString("effort")),"model");
            requests++;
            if(failOnce){failOnce=false;throw new IOException("fixture failure");}
            JSONArray parts=data.getJSONArray("input").getJSONObject(0).getJSONArray("content");
            boolean wide=parts.length()==4;
            ok(data.getString("instructions").contains("circles")&&!data.getString("instructions").contains("expression"),"summary prompt");
            ok(data.getString("instructions").contains("transcript")&&data.getString("instructions").contains("[illegible]"),"verbatim prompt");
            if(wide)wideNotes++;else singleNotes++;
            ok(parts.length()==(wide?4:2),"wrong region count for this note");
            for(int i=1;i<parts.length();i+=2){
                String urlPart=parts.getJSONObject(i).getString("image_url");
                ok(urlPart.startsWith("data:image/png;base64,"),"no image");
                byte[] bytes=android.util.Base64.decode(urlPart.substring(urlPart.indexOf(',')+1),0);
                android.graphics.Bitmap image=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);
                ok(image!=null,"invalid PNG");
                try{
                    // Both marks in note 2 lie near the top left of their own region.
                    // The far mark is deliberately thousands of units off screen.
                    if(wide){
                        ok(image.getWidth()<160 && image.getHeight()<160,"crop");
                        int x=image.getWidth()/2,y=image.getHeight()/2;
                        boolean found=false;
                        for(int u=x-3;u<=x+3;u++)for(int v=y-3;v<=y+3;v++)
                            if((image.getPixel(u,v)&255)<200)found=true;
                        ok(found,"ink missing from region "+((i+1)/2));
                    }
                }finally{image.recycle();}
            }
            String answer="{\"tasks\":[{\"text\":\"Test task\",\"evidence\":\"Test evidence\",\"region\":1},"+
                "{\"text\":\"Call Ada\",\"evidence\":\"Call Ada\",\"region\":1,\"struck\":true},"+
                "{\"text\":\"Priority\",\"evidence\":\"Priority task\",\"starred\":true,\"region\":1}],"+
                "\"summary\":\"Test summary\",\"highlights\":[{\"text\":\"Marked text\",\"region\":1}],"+
                "\"questions\":[{\"q\":\"Test question?\",\"answer\":\"Only in Markdown\"}]}";
            answer=new JSONObject(answer).put("title","Fallback").put("titleLine",wide?"TITLE: Fixture B":"Título Fixture A")
                .put("transcript",wide?"Llamar a Ana\n[viernes?] a las 10\n\n[illegible]":"Otra libreta")
                .put("dates",new JSONArray().put(new JSONObject().put("text","03/04 — reunión").put("evidence","reunión 03/04").put("region",1)))
                .put("insights",new JSONArray().put(new JSONObject().put("text","New fact").put("evidence","Source").put("region",1))).toString();
            return stream(new BufferedReader(new StringReader("data: "+new JSONObject()
                .put("type","response.output_text.delta").put("delta",answer)+"\n\ndata: {\"type\":\"response.completed\",\"response\":{\"usage\":{\"input_tokens\":135,\"output_tokens\":66}}}\n\n")),this);
        }
    }
    PanelSmoke(Notebook.Sheet s){
        sheet=s;a=(Notebook)s.getContext();
        a.actions.close();
        feed=new ActionFeed(a,s){@Override PlanHttp createTransport(){return stub;}};
        a.actions=feed;feed.resume();panel=new SummaryPanel(a,s,new Stub());
    }
    void testPdf()throws Exception{
        File f=File.createTempFile("probe",".pdf",a.getCacheDir());
        try{
            try(FileOutputStream out=new FileOutputStream(f)){ScrollPdf.write(out,"Scroll",sheet.page.freeze());}
            try(android.os.ParcelFileDescriptor fd=android.os.ParcelFileDescriptor.open(f,android.os.ParcelFileDescriptor.MODE_READ_ONLY);
                android.graphics.pdf.PdfRenderer reader=new android.graphics.pdf.PdfRenderer(fd)){
                ok(reader.getPageCount()==2,"sparse PDF");
                try(android.graphics.pdf.PdfRenderer.Page page=reader.openPage(0)){
                    android.graphics.Bitmap bm=android.graphics.Bitmap.createBitmap(1404,1872,android.graphics.Bitmap.Config.ARGB_8888);
                    page.render(bm,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                    ok((bm.getPixel(60,388)&255)<200,"PDF ink");
                    bm.recycle();
                }
            }
        }finally{f.delete();}
        ok(ScrollFiles.available(new HashSet<>(Arrays.asList("F.pdf","F (2).pun")),"F").equals("F (3)"),"no overwrite");
        ok(ScrollFiles.link("","A (2).pun").contains("A%20%282%29.pun"),"relative link");
    }
    void start()throws Exception{
        DiagramSmoke.run(a);
        ReadingSmoke.ink();
        String path="http://127.0.0.1:1234/auth/callback?state=xyz&code=sample&client_id=example";
        ok(PlanLogin.validateCallback(Uri.parse(path),"xyz",null).equals("example"),"callback");
        for(String bad:new String[]{path.replace("xyz","bad"),path+"&error=access_denied",path+"&state=other"}){
            try{PlanLogin.validateCallback(Uri.parse(bad),"xyz",null);throw new AssertionError("callback accepted");}
            catch(Problem expected){}
        }
        try{stream(new BufferedReader(new StringReader("data: {\"type\":\"response.output_text.delta\",\"delta\":\"partial\"}\n")));
            throw new AssertionError("incomplete stream");}catch(Problem expected){}
        if(a.wifi.warning())ok(sheet.hitTool(Paper.WIFI,62)==11,"wifi hit");
        sheet.switchTo(2);
        Ink.Page p=sheet.page;
        for(int j:new int[]{0,12000}){
            Viewport v=new Viewport();v.set(j==0?0:4000,j,1);
            Ink stroke=new Ink(false,v);stroke.input(60,300,0.6f,true);p.commit(stroke);
        }
        sheet.changed();sheet.flush();
        testPdf();
        ActionPages scan=new ActionPages(sheet.page);
        scan.areas.clear();
        scan.areas.add(new InkRegions.Area(0,0));scan.areas.add(new InkRegions.Area(0,InkRegions.DY));
        JSONObject struck=ActionPages.blank();
        scan.append(struck,"{\"summary\":\"\",\"transcript\":\"Call\",\"tasks\":[{\"region\":1,\"text\":\"Call\",\"evidence\":\"Call her\",\"struck\":true}]}",0,1);
        JSONObject open=new JSONObject(struck.toString());
        open.getJSONArray("tasks").getJSONObject(0).remove("struck");
        open.getJSONArray("tasks").getJSONObject(0).remove("done");
        ActionPages.carryChecks(struck,open);
        ok(!open.getJSONArray("tasks").getJSONObject(0).optBoolean("done"),"remove strike reopens");
        String overlap="Esta línea se repite";
        ok(scan.joinTranscript("Inicio\n"+overlap,overlap+"\nFin",1).equals("Inicio\n"+overlap+"\n\nFin"),"overlap");
        ok(scan.joinTranscript("si","si",1).equals("si\n\nsi"),"short repetition retained");
        try{scan.append(ActionPages.blank(),"{\"summary\":\"partial\",\"tasks\":[]}",0,1);
            throw new AssertionError("missing transcript accepted");}catch(Problem expected){}
        panel.show();waitFor(0);
    }
    void waitFor(int phase){
        sheet.postDelayed(()->{
            try{
                ok(++rounds<165,"panel timeout: "+feed.status);
                if(panel.busy||feed.busy){waitFor(phase);return;}
                ok(!panel.failed,"panel error: "+panel.status.getText());
                if(phase==0){
                    PlanVault v=panel.login.vault;
                    JSONObject account=new JSONObject().put("client_id","example").put("scope",PlanLogin.DIRECT)
                            .put("access_token","testing").put("expires",System.currentTimeMillis()+600000);
                    v.save("example",account,true);
                    ok(PlanLogin.signedIn(new PlanVault(a).current()),"secure storage");
                    ok(feed.enabled(1)&&feed.enabled(2)&&feed.pending.isEmpty(),"automatic without bulk scan");
                    feed.save(8,ActionPages.blank().put("reply","Legacy answer").put("updated",100L));
                    feed.saveScan(8,ActionPages.blank().put("updated",200L));
                    ok(new ActionFeed(a,sheet).historyMarkdown(8).contains("Legacy answer"),"prior result preserved");
                    feed.edited(1);feed.edited(2);
                    sheet.anchor.copy(sheet.camera);sheet.preview.copy(sheet.camera);
                    sheet.preview.top+=200;sheet.moving=true;sheet.stopGesture(true);
                    ok(feed.pending.delay(android.os.SystemClock.uptimeMillis())>0,"cancel leaves idle timer");
                    sheet.preview.top=sheet.camera.top+200;sheet.moving=true;sheet.stopGesture(false);
                    ok(feed.pending.next()==2&&feed.pending.delay(android.os.SystemClock.uptimeMillis())==0,
                        "downward release accelerates only this scroll");
                    feed.pending.now(1,0);
                    feed.start();ok(stub.requests==0&&feed.pending.size()==2,"offline guard");
                    stub.disconnected=false;
                    feed.start();waitFor(1);
                }else if(phase==1){
                    if(!feed.pending.isEmpty()){waitFor(1);return;}
                    ok(stub.requests==2&&stub.singleNotes==1&&stub.wideNotes==1&&
                        feed.markdown(1).contains("Fixture A")&&!panel.text().contains("Fixture A")&&panel.text().contains("Fixture B"),"per note");
                    ok(feed.unread(1)&&!feed.unread(2)&&feed.insightCount(1)==1,"unread");
                    ok(ActionPages.explicitTitle("on title - Road map").equals("Road map"),"inline title");
                    String md=panel.text();
                    ok(md.contains("- [x] Call Ada")&&md.contains("- [ ] ★ Priority")&&md.contains("- [ ] Test task"),
                        "pen strike is done, star is open");
                    ok(panel.message().contains("201 tokens")&&panel.message().contains("gpt-6-luna"),"model and usage");
                    ok(md.contains("## Transcript\n\nLlamar a Ana\n[viernes?] a las 10\n\n[illegible]")&&
                        !md.contains("Otra libreta")&&feed.markdown(1).contains("Otra libreta"),"per-scroll transcript");
                    ok(panel.transcriptText.getVisibility()==View.GONE,"compact transcript");
                    panel.transcriptToggle.performClick();
                    ok(panel.transcriptText.getVisibility()==View.VISIBLE&&panel.transcriptText.isTextSelectable()&&
                        panel.transcriptText.getText().toString().contains("[viernes?]"),"read and select transcript");
                    ok(md.contains("## Dates")&&md.contains("03/04 — reunión"),"date retained");
                    ok(md.contains("## Summary")&&md.contains("Test summary")&&md.contains("## Action items"),"sections");
                    ok(md.contains("○ Marked text")&&md.contains("★ Priority")&&md.indexOf("★ Priority")<md.indexOf("Test task"),"priority");
                    ok(md.contains("## Questions")&&md.contains("Only in Markdown"),"markdown answers");
                    for(int k=0;k<panel.thread.getChildCount();k++){
                        View child=panel.thread.getChildAt(k);
                        if(child instanceof android.widget.TextView)
                            ok(!((android.widget.TextView)child).getText().toString().contains("Only in Markdown"),"answer in preview");
                    }
                    android.view.ViewGroup card=(android.view.ViewGroup)panel.thread.getChildAt(panel.thread.getChildCount()-1);
                    ok(card.getChildAt(1).getVisibility()==View.GONE,"card collapsed");
                    card.getChildAt(0).performClick();
                    ok(card.getChildAt(1).getVisibility()==View.VISIBLE&&
                        ((android.widget.TextView)card.getChildAt(1)).getText().toString().equals("Only in Markdown"),"expand answer");
                    ok(sheet.hitTool(Paper.X[Paper.SUMMARY],62)==Paper.SUMMARY,"summary button");
                    feed.checked(2,feed.document(2).getJSONArray("tasks").getJSONObject(0),true);
                    feed.checked(2,feed.document(2).getJSONArray("tasks").getJSONObject(1),false);
                    ok(panel.text().contains("- [ ] Call Ada"),"manual reopen");
                    feed.edited(2);
                    // Advance just the test deadline, avoiding a five-second wall clock wait.
                    sheet.anchor.copy(sheet.camera);sheet.camera.top+=200;sheet.settled();
                    feed.start();waitFor(2);
                }else if(phase==2){
                    ok(stub.requests==2&&feed.pending.isEmpty()&&feed.errors.isEmpty(),"unchanged note check");
                    feed.sleep();feed.resume();feed.descended(2);
                    ok(feed.pending.isEmpty()&&!feed.busy,"wake and scroll skip verified inputs");
                    ok("Update".contentEquals(panel.updateButton.getContentDescription()),"refresh icon");
                    panel.updateButton.performClick();waitFor(3);
                }else if(phase==3){
                    ok(stub.requests==3&&stub.singleNotes==1&&feed.enabled(1)&&panel.text().contains("[x]")&&!panel.text().contains("Fixture A"),"scoped refresh");
                    ok(panel.text().contains("- [ ] Call Ada"),"preserve manual override on refresh");
                    ok(panel.transcriptOpen&&new ActionFeed(a,sheet).markdown(2).contains("Llamar a Ana"),"refresh transcript");
                    ok(feed.prefs.getInt("count.2",0)==0,"identical update archived twice");
                    feed.pause(1);feed.edited(1);
                    ok(!feed.enabled(1)&&feed.enabled(2)&&!feed.pending.contains(1),"per-note pause");
                    JSONObject cleared=ActionPages.blank().put("updated",System.currentTimeMillis());
                    feed.saveScan(1,cleared);
                    ok(feed.historyMarkdown(1).contains("Otra libreta")&&!feed.markdown(1).contains("Otra libreta"),"prior transcript in history");
                    ok(new ActionFeed(a,sheet).historyMarkdown(1).contains("Only in Markdown"),"history after erase");
                    feed.prefs.edit().putString("kept.2","Private kept text").apply();
                    ok(!panel.text().contains("Private kept text")&&feed.historyMarkdown(2).contains("Private kept text"),"private kept");
                    ok(new ActionFeed(a,sheet).markdown(2).contains("[x]"),"disk persistence");
                    feed.document(2).put("diagrams",new JSONArray().put(DiagramSmoke.diagram()));
                    panel.render(false);
                    android.text.Spanned content=(android.text.Spanned)((android.widget.TextView)panel.thread.getChildAt(2)).getText();
                    ok(content.getSpans(0,content.length(),DiagramSpan.class).length==1,"summary diagram");
                    feed.document(2).remove("diagrams");
                    panel.dismiss();
                    ok(sheet.getHeight()==a.paperBody.getHeight()&&sheet.hitTool(1042,Paper.MID)==-1,"full paper without T");
                    JSONObject old=feed.document(2);
                    old.remove("transcript");feed.save(2,old);
                    feed.pause(2);feed.descended(2);
                    ok(feed.pending.isEmpty()&&!feed.repeat.contains(2),"paused backfill");
                    feed.prefs.edit().remove("paused.2").apply();
                    stub.disconnected=true;
                    feed.descended(2);feed.start();
                    ok(stub.requests==3&&feed.pending.contains(2)&&feed.repeat.contains(2),"offline backfill queued");
                    stub.disconnected=false;stub.failOnce=true;feed.start();
                    feed.descended(2);
                    ok(feed.pending.isEmpty(),"single backfill running");
                    waitFor(4);
                }else if(phase==4){
                    ok(stub.requests==4&&feed.errors.containsKey(2)&&feed.repeat.contains(2),"failed backfill retained");
                    feed.pending.now(2,0);feed.start();waitFor(5);
                }else if(phase==6){
                    panel.models();waitFor(7);
                }else if(phase==7){
                    ModelPicker p=panel.picker;
                    ok(p!=null&&p.dialog.isShowing()&&p.policy.available.size()==3,"model catalog shown");
                    p.values[0].performClick();p.menu.getListView().performItemClick(null,2,2);
                    p.values[1].performClick();p.menu.getListView().performItemClick(null,0,0);
                    p.values[2].performClick();p.menu.getListView().performItemClick(null,0,0);
                    p.dialog.getButton(-1).performClick();waitFor(8);
                }else if(phase==8){
                    PlanVault saved=new PlanVault(a);
                    ModelPolicy p=PlanLogin.policy(saved.current());
                    ok(Arrays.equals(p.selected,new String[]{"gpt-5.4-mini","",""}),"model settings persisted");
                    PlanLogin login=new PlanLogin(saved,stub);
                    try{login.saveModels("elsewhere",ModelPolicy.DEFAULTS);throw new AssertionError("account switch");}
                    catch(Problem expected){}
                    try{login.saveModels("example",new String[]{"hidden","",""});throw new AssertionError("unlisted");}
                    catch(Problem expected){}
                    ok(login.models(true).selected[0].equals("gpt-5.4-mini"),"catalog refresh preserves choices");
                    login.saveModels("example",ModelPolicy.DEFAULTS);
                    ModelPolicy defaults=PlanLogin.policy(new PlanVault(a).current());
                    ok(defaults.usable(0)&&defaults.specialist(1)==null,"restore defaults with missing specialist");
                    ok(PlanLogin.policy(new JSONObject()).selected[0].equals(ModelPolicy.LUNA),"separate account defaults");
                    ok(stub.requests==5,"picker sends no images");
                    panel.dismiss();
                    Log.i("PuntoCheck","PASS 4 · model catalog and settings, routing, transcript, PDF, Markdown, archive, offline");
                }else{
                    ok(stub.requests==5&&feed.pending.isEmpty()&&!feed.repeat.contains(2)&&
                        feed.markdown(2).contains("Llamar a Ana"),"retry updates Markdown");
                    Library library=new Library(a,sheet);library.show();library.display(true);
                    android.widget.ListView list=library.documents;
                    android.widget.TextView preview=(android.widget.TextView)list.getAdapter().getView(0,null,list);
                    android.text.Spanned rendered=(android.text.Spanned)preview.getText();
                    String visible=rendered.toString();
                    ok(visible.contains("Fixture B")&&visible.contains("☑")&&visible.contains("☐")&&
                        visible.contains("Llamar a Ana")&&visible.contains("Marked text")&&!visible.contains("##")&&!visible.contains("**")&&
                        !visible.contains("[x]")&&rendered.getSpans(0,visible.length(),android.text.style.StyleSpan.class).length>=3,
                        "render Markdown in combined view");
                    ok(feed.markdown(2).contains("## Summary")&&feed.markdown(2).contains("[x]"),"source remains Markdown");
                    ok(list.getCount()==1&&list.getItemIdAtPosition(0)==2,"empty scroll filtered");
                    ReadingSmoke.library(sheet,library,rendered);
                    feed.saveScan(1,ActionPages.blank().put("summary","Other").put("updated",1L));
                    library.display(true);
                    ok(library.documents.getCount()==2,"combined markdown");
                    feed.erased(1,new Ink.Page());
                    ok(library.documents.getCount()==1&&!feed.markdown(1).contains("Other"),"erase removes Markdown");
                    feed.purge(1);ok(!feed.historyMarkdown(1).contains("Only in Markdown"),"purge");
                    feed.erased(2,sheet.page);
                    library.display(true);
                    android.widget.TextView sketchOnly=(android.widget.TextView)library.documents.getAdapter()
                        .getView(0,null,library.documents);
                    ok(library.documents.getItemIdAtPosition(0)==2&&!feed.hasContent(feed.document(2))&&
                        ReadingSmoke.previews((android.text.Spanned)sketchOnly.getText()).length==2,"ink without recognition");
                    library.dismiss();
                    ok(sheet.titleBox.enabled&&sheet.disk.open(2,false).markdownRef.equals("sheet-2.md"),"box and sidecar");
                    feed.pause(2);
                    panel=new SummaryPanel(a,sheet,stub);panel.showAccount=false;panel.show();waitFor(6);
                }
            }catch(Throwable ex){Log.e("PuntoCheck","FAIL panel",ex);}
        },90);
    }
}
