package mx.punto;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

class PlanHttp {
    static final String AUTH="https://auth.openai.com", API="https://api.openai.com/v1";
    static final String TOKEN=AUTH+"/api/accounts/oauth/token";
    static final String CATALOG=API+"/models", RESPONSES=API+"/responses";
    static final class Problem extends IOException {
        Problem(String text){super(text);}
    }
    static String form(String... fields)throws Exception{
        StringBuilder b=new StringBuilder();
        for(int i=0;i<fields.length;i+=2){
            if(i!=0)b.append('&');
            b.append(fields[i]).append('=').append(URLEncoder.encode(fields[i+1],"UTF-8"));
        }
        return b.toString();
    }
    static void check(boolean ok,String why)throws Problem{if(!ok)throw new Problem(why);}
    private volatile HttpsURLConnection active;
    volatile boolean closed,readingInk;
    boolean offline(WifiStatus wifi){return wifi.offline();}
    void close(){
        closed=true;
        HttpsURLConnection old=active;
        if(old!=null)new Thread(old::disconnect,"Punto-disconnect").start();
    }
    static Problem failure(String code,int status){
        if(code.contains("usage_limit") || code.contains("usage_unavailable") || status==429)
            return new Problem("Plan limit or temporary rate limit. Check Manage usage before trying again.");
        if(status==401 || "invalid_grant".equals(code))
            return new Problem("Sign in again from Account. Your document is still here.");
        if(code.contains("model_not_found"))
            return new Problem("Model unavailable. Check More → Models.");
        if(status==403)
            return new Problem("Access unavailable. Check your plan and reconnect from Account.");
        if(status>=500)return new Problem("OpenAI is temporarily unavailable. Try again later.");
        return new Problem("Request failed"+(status>0?" (HTTP "+status+")":"")+
                (code.matches("[a-zA-Z0-9_]{1,70}")?" · "+code:"")+".");
    }
    JSONObject lastUsage;
    static String stream(BufferedReader in)throws Exception{return stream(in,null);}
    static String stream(BufferedReader in,PlanHttp meter)throws Exception{
        if(meter!=null)meter.lastUsage=null;
        StringBuilder text=new StringBuilder();
        String line;
        while((line=in.readLine())!=null){
            if(!line.startsWith("data:"))continue;
            String raw=line.substring(5).trim();
            if(raw.isEmpty())continue;
            if(raw.equals("[DONE]"))break;
            JSONObject e=new JSONObject(raw);
            String type=e.optString("type");
            if("response.output_text.delta".equals(type))text.append(e.getString("delta"));
            if("response.refusal.delta".equals(type))text.append(e.getString("delta"));
            if("response.completed".equals(type)){
                check(text.toString().trim().length()>0,"Empty recognition result. Try again.");
                JSONObject response=e.optJSONObject("response");
                if(meter!=null&&response!=null)meter.lastUsage=response.optJSONObject("usage");
                return text.toString().trim();
            }
            if("response.failed".equals(type)||"error".equals(type)||"response.incomplete".equals(type)){
                JSONObject r=e.optJSONObject("response");
                JSONObject error=(r==null?e:r).optJSONObject("error");
                throw failure((error==null?e:error).optString("code"),0);
            }
            check(text.length()<160000,"Reply too long. Try a smaller selection.");
        }
        throw new Problem("Connection interrupted. The incomplete answer was discarded.");
    }
    String request(String endpoint,String body,String access)throws Exception{
        check(!closed,"Cancelled.");
        URL url=new URL(endpoint);
        check("https".equals(url.getProtocol()) && (url.getHost().equals("auth.openai.com") ||
                url.getHost().equals("api.openai.com")) && url.getUserInfo()==null &&
                url.getPort()==-1,"Unexpected OpenAI endpoint.");
        HttpsURLConnection c=(HttpsURLConnection)url.openConnection();
        active=c;
        boolean chat=RESPONSES.equals(endpoint);
        try{
            c.setConnectTimeout(15000);c.setReadTimeout(chat?120000:20000);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);
            c.setRequestProperty("Accept",chat?"text/event-stream":"application/json");
            if(access!=null)c.setRequestProperty("Authorization","Bearer "+access);
            if(body!=null){
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                c.setDoOutput(true);c.setRequestMethod("POST");
                c.setRequestProperty("Content-Type",chat?"application/json":"application/x-www-form-urlencoded");
                c.setFixedLengthStreamingMode(bytes.length);
                check(!closed,"Cancelled.");
                try(OutputStream os=c.getOutputStream()){os.write(bytes);}
            }
            int status=c.getResponseCode();
            if(status!=200){
                String code="";
                try(InputStream err=c.getErrorStream()){
                    if(err!=null){
                        JSONObject error=new JSONObject(read(err));
                        JSONObject obj=error.optJSONObject("error");
                        code=obj==null?error.optString("error"):obj.optString("code");
                    }
                }catch(Exception ignored){}
                throw failure(code,status);
            }
            try(InputStream raw=c.getInputStream()){
                if(chat)return stream(new BufferedReader(new InputStreamReader(raw,StandardCharsets.UTF_8)),this);
                return read(raw);
            }
        }finally{active=null;c.disconnect();}
    }
    static String read(InputStream is)throws IOException{
        ByteArrayOutputStream buf=new ByteArrayOutputStream();
        byte[] part=new byte[8192];int n;
        while((n=is.read(part))!=-1){
            check(buf.size()+n<4194304,"Response is too large.");buf.write(part,0,n);
        }
        return new String(buf.toByteArray(),StandardCharsets.UTF_8);
    }
}
