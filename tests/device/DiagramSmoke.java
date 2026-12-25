package mx.punto;

import android.graphics.*;
import android.text.*;
import org.json.*;
import java.util.*;
import static mx.punto.PanelSmoke.ok;
import static mx.punto.PlanLogin.*;
import static mx.punto.ModelPolicy.*;

final class DiagramSmoke extends PlanHttp {
    final ArrayList<String> calls=new ArrayList<>();
    String route;
    boolean fail;
    String firstInput;
    static JSONObject diagram()throws Exception{
        return new JSONObject().put("region",1)
            .put("nodes",new JSONArray(Arrays.asList("Hitch Scroll","Brain","Tasks","Conocimiento")))
            .put("edges",new JSONArray("[[1,2,\"arrow\"],[2,3,\"arrow\"],[2,4,\"arrow\"],[2,4,\"arrow\"],[9,3,\"line\"]]"));
    }
    @Override String request(String path,String body,String token)throws Exception{
        ok(RESPONSES.equals(path)&&"probe".equals(token),"fake transport only");
        JSONObject data=new JSONObject(body);
        String model=data.getString("model"),images=data.getJSONArray("input").toString();
        String prompt=data.getString("instructions");
        ok(prompt.contains("sentence case")&&prompt.contains("lowercase within ordinary words")
            &&prompt.contains("Revisar el diseño con Ana")&&prompt.contains("HitchNote, USB-C, mAh, iPad")
            &&prompt.contains("case-sensitive identifiers"),"selective casing on "+model);
        if(calls.isEmpty()){
            firstInput=images;
            ok(prompt.contains("route=visual")&&prompt.contains("route=reasoning"),"only router decides");
        }else ok(firstInput.equals(images)&&!prompt.contains("route="),"same images, no recursion");
        ok(data.getBoolean("stream")&&!data.getBoolean("store"),"ChatGPT plan stream");
        if(model.equals("fixture-future"))ok(!data.has("reasoning"),"unknown model uses its defaults");
        calls.add(model);
        lastUsage=new JSONObject().put("input_tokens",80).put("output_tokens",20);
        if(fail&&calls.size()>1)return "{\"summary\":\"partial\"}";
        return ActionPages.blank().put("transcript","Hitch Scroll").put("summary",model)
            .put("route",calls.size()==1?route:"reasoning").put("diagrams",new JSONArray().put(diagram())).toString();
    }
    JSONObject test(PlanVault vault,ActionPages scan,String decision,String... expected)throws Exception{
        route=decision;calls.clear();
        ScrollReader reader=new ScrollReader(scan,new PlanLogin(vault,this),this,()->true);
        JSONObject doc=reader.batch(ActionPages.blank(),0,1);reader.usage(doc);
        ok(calls.equals(Arrays.asList(expected)),"routing "+decision+" "+calls);
        ok(doc.getInt("inputTokens")==80*calls.size()&&doc.getInt("outputTokens")==20*calls.size(),"total usage");
        ok(doc.getString("summary").equals(fail?LUNA:expected[expected.length-1]),"only final result");
        return doc;
    }
    static void run(Notebook owner)throws Exception{
        JSONArray catalog=new JSONArray("[{\"slug\":\"gpt-6.3-astra\",\"visibility\":\"list\"},{\"slug\":\"gpt-6-luna\",\"visibility\":\"hide\"}]");
        catalog.put(new JSONObject().put("slug",TERRA).put("visibility","list")
            .put("input_modalities",new JSONArray().put("text")));
        ok(listed(catalog).length()==1&&listed(catalog).getString(0).equals(ASTRA),"skip hidden and text-only");
        PlanVault vault=new PlanVault(owner);
        vault.selected="fixture";
        JSONObject profile=new JSONObject().put("visionCatalog",new JSONArray(Arrays.asList(LUNA,TERRA,ASTRA)))
            .put("visionVersion",CATALOG_VERSION).put("catalogTime",System.currentTimeMillis()).put("client_id","fixture")
            .put("scope",DIRECT).put("access_token","probe").put("expires",System.currentTimeMillis()+600000);
        vault.accounts.put(vault.selected,profile);
        Ink.Page page=new Ink.Page();
        Ink stroke=new Ink(false);
        stroke.input(100,100,.5f,false);stroke.input(260,180,.5f,true);page.commit(stroke);
        ActionPages scan=new ActionPages(page);
        DiagramSmoke h=new DiagramSmoke();
        h.test(vault,scan,"keep",LUNA);
        h.test(vault,scan,"arbitrary-model",LUNA);
        h.test(vault,scan,"reasoning",LUNA,ASTRA);
        JSONObject doc=h.test(vault,scan,"visual",LUNA,TERRA);
        profile.put("visionCatalog",new JSONArray(Arrays.asList(LUNA,TERRA)));
        ok(h.test(vault,scan,"reasoning",LUNA).optBoolean("fallback"),"unavailable specialist");
        h.fail=true;
        ok(h.test(vault,scan,"visual",LUNA,TERRA).optBoolean("fallback"),"incomplete specialist");
        h.fail=false;
        profile.put("modelChoices",new JSONArray(Arrays.asList("fixture-future",LUNA,"")));
        try{h.test(vault,scan,"visual");throw new AssertionError("missing router");}
        catch(Problem expected){ok(h.calls.isEmpty(),"missing router sends no ink");}
        profile.getJSONArray("visionCatalog").put("fixture-future");
        h.test(vault,scan,"visual","fixture-future",LUNA);
        h.test(vault,scan,"reasoning","fixture-future");
        h.test(vault,scan,ASTRA,"fixture-future");
        profile.getJSONArray("modelChoices").put(1,"fixture-future");
        h.test(vault,scan,"visual","fixture-future");
        Diagram.collect(doc,new JSONArray().put(diagram()).put(diagram().put("region",3)),0,1);
        JSONArray graphs=doc.getJSONArray("diagrams");
        ok(graphs.length()==1&&graphs.getJSONObject(0).getJSONArray("edges").length()==3,"bounded graph");
        String md=owner.actions.body(doc);
        ok(md.contains("flowchart TD")&&md.contains("n2 --> n4"),"Mermaid links");
        Spanned styled=(Spanned)Markdown.render(md,31);
        DiagramSpan[] spans=styled.getSpans(0,styled.length(),DiagramSpan.class);
        ok(spans.length==1&&!styled.toString().contains("flowchart TD"),"native Markdown graph");
        android.widget.TextView v=new android.widget.TextView(owner);
        v.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,31);v.setText(styled);
        v.measure(android.view.View.MeasureSpec.makeMeasureSpec(1280,android.view.View.MeasureSpec.EXACTLY),0);
        v.layout(0,0,1280,v.getMeasuredHeight());
        Bitmap bm=Bitmap.createBitmap(1280,v.getHeight(),Bitmap.Config.ARGB_8888);
        Canvas c=new Canvas(bm);c.drawColor(Color.WHITE);v.draw(c);
        ok(v.getHeight()>400,"diagram layout");
        bm.recycle();
        graphs.getJSONObject(0).getJSONArray("nodes").put(0,"A\"]\n"+Diagram.FENCE+"<tag> & #");
        String safe=owner.actions.body(doc);
        ok(!safe.contains("<tag>")&&safe.contains("#34;")&&safe.contains("#96;"),"escaped label");
        Spanned result=(Spanned)Markdown.render(safe,31);
        DiagramSpan[] escaped=result.getSpans(0,result.length(),DiagramSpan.class);
        ok(escaped.length==1,"escaped graph preview");
        android.util.Log.i("PuntoCheck","Checked routing and diagrams");
    }
}
