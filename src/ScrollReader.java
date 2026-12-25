package mx.punto;

import java.util.LinkedHashSet;
import java.util.function.BooleanSupplier;
import org.json.*;
import static mx.punto.PlanHttp.*;

/** One full read, with at most one specialist pass over the same cropped images. */
final class ScrollReader {
    private final ActionPages scan;
    private final PlanLogin login;
    private final PlanHttp http;
    private final BooleanSupplier current;
    private final LinkedHashSet<String> models=new LinkedHashSet<>();
    private long input,output;
    private boolean measured=true,fallback;

    ScrollReader(ActionPages scan,PlanLogin login,PlanHttp http,BooleanSupplier current){
        this.scan=scan;this.login=login;this.http=http;this.current=current;
    }
    private void active()throws Problem{
        check(!http.closed&&current.getAsBoolean(),"Update stopped.");
    }
    private JSONObject read(String model,String token,JSONArray images,boolean router)throws Exception{
        String body=scan.payload(images,model,router);
        active();
        http.readingInk=true;
        http.lastUsage=null;
        try{
            active();
            models.add(model);
            return ActionPages.answer(http.request(RESPONSES,body,token));
        }finally{
            http.readingInk=false;
            JSONObject usage=http.lastUsage;
            if(usage==null||usage.optLong("input_tokens",-1)<0||usage.optLong("output_tokens",-1)<0)
                measured=false;
            else{
                input+=usage.optLong("input_tokens");
                output+=usage.optLong("output_tokens");
            }
        }
    }
    JSONObject batch(JSONObject doc,int start,int end)throws Exception{
        active();
        ModelPolicy policy=login.models(false);
        check(policy.usable(ModelPolicy.ROUTER),"Router unavailable. Choose a router in More → Models. No ink sent.");
        String token=login.vault.current().getString("access_token");
        active();
        JSONArray images=scan.images(start,end);
        JSONObject base=read(policy.selected[ModelPolicy.ROUTER],token,images,true);
        active();
        int role=ModelPolicy.role(base.optString("route"));
        String next=policy.specialist(role);
        if(next!=null){
            try{
                JSONObject refined=read(next,token,images,false);
                active();
                // Discard a partial specialist result without merging it into the first answer.
                JSONObject candidate=new JSONObject(doc.toString());
                scan.append(candidate,refined,start,end);
                check(base.optString("transcript").trim().isEmpty()||!refined.optString("transcript").trim().isEmpty(),
                    "Missing handwriting.");
                if(Diagram.present(base)){
                    JSONObject validated=new JSONObject();
                    Diagram.collect(validated,refined.optJSONArray("diagrams"),start,end);
                    check(Diagram.present(validated),"Missing diagram.");
                }
                return candidate;
            }catch(Exception failed){
                active();
                fallback=true;
            }
        }else if(role!=ModelPolicy.ROUTER&&!policy.selected[role].isEmpty()&&!policy.usable(role)){
            fallback=true;
        }
        scan.append(doc,base,start,end);
        return doc;
    }
    void usage(JSONObject doc)throws JSONException{
        doc.put("model",String.join(" + ",models));
        if(fallback)doc.put("fallback",true);
        if(measured)doc.put("inputTokens",input).put("outputTokens",output);
    }
}
