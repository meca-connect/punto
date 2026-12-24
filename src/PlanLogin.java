package mx.punto;

import android.net.Uri;
import android.util.Base64;
import java.net.*;
import java.io.*;
import java.security.*;
import java.security.spec.RSAPublicKeySpec;
import java.math.BigInteger;
import java.util.*;
import java.util.function.Consumer;
import org.json.*;
import static java.nio.charset.StandardCharsets.UTF_8;
import static mx.punto.PlanHttp.*;

/** Public OAuth client. Only the user's browser sees their ChatGPT sign-in. */
final class PlanLogin {
    static final String NEW="dynamic_agent_client";
    static final String LUNA="gpt-6-luna",TERRA="gpt-6.1-terra",ASTRA="gpt-6.3-astra";
    static boolean visible(JSONArray models,String slug){
        for(int i=0;i<models.length();i++){
            JSONObject m=models.optJSONObject(i);
            if(m!=null&&slug.equals(m.optString("slug"))&&"list".equals(m.optString("visibility")))return true;
        }
        return false;
    }
    static String choose(JSONArray models)throws Problem{
        if(visible(models,LUNA))return LUNA;
        throw new Problem("Luna is unavailable on this plan. No ink sent.");
    }
    String model(){return vault.current().optString("vision");}
    String specialist(String route){
        if(!LUNA.equals(model()))return null;
        JSONObject account=vault.current();
        if("terra".equals(route)&&account.optBoolean("terra"))return TERRA;
        if("astra".equals(route)&&account.optBoolean("astraAvailable"))return ASTRA;
        return null;
    }
    static final String DIRECT="chatgpt.tokens.use.direct";
    private static final int URL_FLAGS=Base64.URL_SAFE|Base64.NO_WRAP|Base64.NO_PADDING;
    final PlanVault vault;
    final PlanHttp http;
    private volatile ServerSocket listener;
    PlanLogin(PlanVault v,PlanHttp h){vault=v;http=h;}
    void cancel(){
        ServerSocket s=listener;
        if(s!=null)try{s.close();}catch(IOException ignored){}
    }
    static String b64(byte[] data){return Base64.encodeToString(data,URL_FLAGS);}
    static byte[] un64(String text){return Base64.decode(text,URL_FLAGS);}
    static String random(){
        byte[] data=new byte[32];new SecureRandom().nextBytes(data);return b64(data);
    }
    static String required(JSONObject obj,String key)throws Exception{
        String value=obj.optString(key,"");check(!value.isEmpty(),"Missing "+key+" in sign-in response.");return value;
    }
    static boolean granted(JSONObject o){
        return o!=null && Arrays.asList(o.optString("scope").split("\\s+")).contains(DIRECT);
    }
    static boolean signedIn(JSONObject o){return granted(o)&&!o.optString("access_token").isEmpty();}
    static String label(JSONObject o){
        if(o==null)return "Not connected";
        String id=o.optString("client_id");
        return o.optString("email","Account")+" · "+id.substring(Math.max(0,id.length()-5));
    }
    static String validateCallback(Uri callback,String state,String prior)throws Exception{
        check(callback.getQueryParameters("state").size()==1 && state.equals(callback.getQueryParameter("state")),
                "Invalid sign-in state.");
        check(callback.getQueryParameter("error")==null,"ChatGPT sign-in was cancelled or denied.");
        String client=callback.getQueryParameter("client_id");
        if(client==null)client=prior;
        check(client!=null && client.matches("[A-Za-z0-9._-]{3,256}") && !NEW.equals(client) &&
                (prior==null || prior.equals(client)),"Sign-in registration did not match.");
        check(callback.getQueryParameters("code").size()==1 && !callback.getQueryParameter("code").isEmpty(),
                "No sign-in code received.");
        return client;
    }
    private static String firstLine(InputStream is)throws Exception{
        ByteArrayOutputStream line=new ByteArrayOutputStream();
        while(line.size()<16384){
            int b=is.read();if(b<0 || b=='\n')break;
            if(b!='\r')line.write(b);
        }
        return new String(line.toByteArray(),UTF_8);
    }
    private Uri callback(ServerSocket socket,String state)throws Exception{
        long until=android.os.SystemClock.elapsedRealtime()+300000;
        while(!http.closed){
            long remain=until-android.os.SystemClock.elapsedRealtime();
            check(remain>0,"Sign-in expired. Try again.");
            socket.setSoTimeout((int)remain);
            try(Socket client=socket.accept()){
                client.setSoTimeout(2000);
                String[] parts=firstLine(client.getInputStream()).split(" ");
                if(parts.length!=3 || !"GET".equals(parts[0]) || !parts[1].startsWith("/auth/callback?"))continue;
                Uri redirect=Uri.parse("http://127.0.0.1"+parts[1]);
                if(!state.equals(redirect.getQueryParameter("state")))continue;
                String complete="HTTP/1.1 200 OK\r\nContent-Type: text/plain; charset=utf-8\r\n"+
                        "Cache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n"+
                        "Return to Hitch Scroll to finish connecting your account.";
                client.getOutputStream().write(complete.getBytes(UTF_8));
                return redirect;
            }
        }
        throw new Problem("Sign-in cancelled.");
    }
    void login(String prior,Consumer<Uri> launch)throws Exception{
        String state=random(),nonce=random(),verifier=random();
        String challenge=b64(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(UTF_8)));
        String id,redirect,code;
        try(ServerSocket s=new ServerSocket(0,4,InetAddress.getByName("127.0.0.1"))){
            listener=s;
            check(!http.closed,"Cancelled.");
            redirect="http://127.0.0.1:"+s.getLocalPort()+"/auth/callback";
            String query=form("client_id",prior==null?NEW:prior,"ext_agent_host_id",vault.host,
                    "response_type","code","redirect_uri",redirect,
                    "scope","openid profile email offline_access resource.invoke "+DIRECT,
                    "resource",API,"state",state,"nonce",nonce,"code_challenge_method","S256",
                    "code_challenge",challenge);
            if(prior==null)query+="&agent_name_hint=Hitch%20Scroll";
            launch.accept(Uri.parse(AUTH+"/api/accounts/authorize?"+query));
            Uri result=callback(s,state);
            id=validateCallback(result,state,prior);code=result.getQueryParameter("code");
        }finally{listener=null;}
        JSONObject old=vault.accounts.optJSONObject(id);
        if(old==null){
            old=new JSONObject().put("client_id",id);
            vault.save(id,old,false);
        }
        JSONObject response=new JSONObject(http.request(TOKEN,form("grant_type","authorization_code",
                "client_id",id,"code",code,"code_verifier",verifier,"redirect_uri",redirect,"resource",API),null));
        JSONObject claims=verify(required(response,"id_token"),id,nonce);
        String sub=required(claims,"sub");
        check(!old.has("sub") || sub.equals(old.getString("sub")),"Different account. Add it separately.");
        JSONObject record=new JSONObject().put("client_id",id).put("sub",sub)
                .put("email",claims.optString("email","ChatGPT")).put("id_token",response.getString("id_token"));
        update(record,response);
        vault.save(id,record,true);
        check(granted(record),"Plan usage was not authorized. Check ChatGPT settings.");
        catalog(record);
    }
    JSONObject verify(String token,String client,String nonce)throws Exception{
        String[] parts=token.split("\\.",-1);
        check(parts.length==3,"Invalid identity response.");
        JSONObject header=new JSONObject(new String(un64(parts[0]),UTF_8));
        check("RS256".equals(header.optString("alg")),"Unsupported identity signature.");
        String kid=required(header,"kid");
        JSONArray keys=new JSONObject(http.request(AUTH+"/.well-known/jwks.json",null,null)).getJSONArray("keys");
        boolean verified=false;
        for(int i=0;i<keys.length();i++){
            JSONObject k=keys.getJSONObject(i);
            if(!kid.equals(k.optString("kid")) || !"RSA".equals(k.optString("kty")) ||
                    !"sig".equals(k.optString("use","sig")) || !"RS256".equals(k.optString("alg","RS256")))continue;
            RSAPublicKeySpec spec=new RSAPublicKeySpec(new BigInteger(1,un64(k.getString("n"))),
                    new BigInteger(1,un64(k.getString("e"))));
            Signature sig=Signature.getInstance("SHA256withRSA");
            sig.initVerify(KeyFactory.getInstance("RSA").generatePublic(spec));
            sig.update((parts[0]+"."+parts[1]).getBytes(UTF_8));verified=sig.verify(un64(parts[2]));
            if(verified)break;
        }
        check(verified,"Could not verify the ChatGPT identity.");
        JSONObject claims=new JSONObject(new String(un64(parts[1]),UTF_8));
        JSONArray aud=claims.optJSONArray("aud");
        boolean audience=client.equals(claims.optString("aud"));
        if(aud!=null)for(int i=0;i<aud.length();i++)audience|=client.equals(aud.optString(i));
        long now=System.currentTimeMillis()/1000;
        check(AUTH.equals(claims.optString("iss")) && audience && client.equals(claims.optString("azp",client)) &&
                nonce.equals(claims.optString("nonce")) && claims.optLong("exp")>now &&
                claims.optLong("nbf",0)<=now+60 && claims.optLong("iat")<=now+60,
                "Identity check failed. Check the Nomad clock and try again.");
        return claims;
    }

    private void update(JSONObject record,JSONObject response)throws Exception{
        check("Bearer".equalsIgnoreCase(response.optString("token_type","Bearer")),"Invalid sign-in type.");
        record.put("access_token",required(response,"access_token"))
                .put("expires",System.currentTimeMillis()+1000L*response.optLong("expires_in",3600));
        for(String key:new String[]{"scope","refresh_token"})
            if(response.has(key))record.put(key,response.getString(key));
    }
    void catalog(JSONObject account)throws Exception{
        check(granted(account),"Enable plan usage in ChatGPT.");
        JSONArray models=new JSONObject(http.request(CATALOG,null,account.getString("access_token"))).getJSONArray("models");
        account.put("vision",choose(models)).put("terra",visible(models,TERRA)).put("astraAvailable",visible(models,ASTRA))
            .put("visionVersion",4).put("catalogTime",System.currentTimeMillis());
        account.remove("astra");
        vault.save(account.getString("client_id"),account,true);
    }
    String access()throws Exception{
        JSONObject a=vault.current();
        check(signedIn(a),"Connect a ChatGPT plan first.");
        String id=a.getString("client_id");
        if(a.optLong("expires")<System.currentTimeMillis()+90000){
            check(a.has("refresh_token"),"Sign in again from Account.");
            JSONObject response=new JSONObject(http.request(TOKEN,form("grant_type","refresh_token",
                    "client_id",id,"refresh_token",a.getString("refresh_token"),"resource",API),null));
            update(a,response);vault.save(id,a,true);
            check(granted(a),"Your account no longer allows plan usage.");
        }
        if(a.optInt("visionVersion")!=4||!LUNA.equals(model())||System.currentTimeMillis()-a.optLong("catalogTime")>3600000)catalog(a);
        return a.getString("access_token");
    }
    boolean logout()throws Exception{
        JSONObject a=vault.current();
        String id=a.getString("client_id");
        boolean revoked=false;
        if(a.has("refresh_token")){
            for(int i=0;i<2&&!revoked;i++){
                try{
                    if(i>0)Thread.sleep(700);
                    String endpoint=new JSONObject(http.request(AUTH+"/.well-known/openid-configuration",null,null))
                            .getString("revocation_endpoint");
                    check(endpoint.startsWith(AUTH+"/"),"Invalid revocation address.");
                    http.request(endpoint,form("token",a.getString("refresh_token"),
                            "token_type_hint","refresh_token","client_id",id),null);
                    revoked=true;
                }catch(Exception ignored){}
            }
        }
        for(String key:new String[]{"access_token","refresh_token","scope","expires","id_token","astra","vision","terra","astraAvailable","catalogTime"})a.remove(key);
        vault.save(id,a,true);
        return revoked;
    }
}
