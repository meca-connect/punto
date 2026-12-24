package mx.punto;

import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Data only. The model supplies labels and indexed edges, never Mermaid source. */
final class Diagram {
    static final int MAX_NODES=24,MAX_EDGES=40,MAX_GRAPHS=12;
    static final String FENCE="\u0060\u0060\u0060";
    final ArrayList<String> nodes=new ArrayList<>();
    final ArrayList<Edge> edges=new ArrayList<>();
    static final class Edge {
        final int from,to;
        final boolean arrow;
        Edge(int from,int to,boolean arrow){this.from=from;this.to=to;this.arrow=arrow;}
    }

    private boolean addNode(Object value){
        if(!(value instanceof String)||nodes.size()>=MAX_NODES)return false;
        String label=((String)value).replaceAll("[\\p{Cc}\\p{Cf}\\p{Z}]+"," ").trim();
        if(label.isEmpty()||label.length()>96)return false;
        nodes.add(label);return true;
    }
    private void connect(int a,int b,String kind){
        if(a<0||a>=nodes.size()||b<0||b>=nodes.size()||a==b||edges.size()>=MAX_EDGES)return;
        boolean arrow="arrow".equals(kind);
        if(!arrow&&!"line".equals(kind))return;
        for(Edge e:edges)if(e.arrow==arrow&&((e.from==a&&e.to==b)||(!arrow&&e.from==b&&e.to==a)))return;
        edges.add(new Edge(a,b,arrow));
    }
    static Diagram read(JSONObject value){
        if(value==null)return null;
        JSONArray labels=value.optJSONArray("nodes"),links=value.optJSONArray("edges");
        if(labels==null||links==null||labels.length()>MAX_NODES||links.length()>MAX_EDGES)return null;
        Diagram g=new Diagram();
        for(int i=0;i<labels.length();i++)if(!g.addNode(labels.opt(i)))return null;
        for(int i=0;i<links.length();i++){
            JSONArray link=links.optJSONArray(i);
            if(link==null||link.length()!=3||!(link.opt(0) instanceof Integer)||!(link.opt(1) instanceof Integer))continue;
            g.connect(link.optInt(0)-1,link.optInt(1)-1,link.optString(2));
        }
        if(g.edges.isEmpty())return null;
        // Drop disconnected labels if a connector was invalid or too uncertain.
        BitSet used=new BitSet();
        for(Edge e:g.edges){used.set(e.from);used.set(e.to);}
        if(used.cardinality()==g.nodes.size())return g;
        Diagram compact=new Diagram();
        int[] map=new int[g.nodes.size()];
        for(int i=0;i<map.length;i++)if(used.get(i)){
            map[i]=compact.nodes.size();compact.nodes.add(g.nodes.get(i));
        }
        for(Edge e:g.edges)compact.connect(map[e.from],map[e.to],e.arrow?"arrow":"line");
        return compact;
    }
    private JSONObject json(int region)throws JSONException{
        JSONArray links=new JSONArray();
        for(Edge e:edges)links.put(new JSONArray().put(e.from+1).put(e.to+1).put(e.arrow?"arrow":"line"));
        return new JSONObject().put("region",region).put("nodes",new JSONArray(nodes)).put("edges",links);
    }
    static void collect(JSONObject result,JSONArray input,int start,int end)throws JSONException{
        if(input==null)return;
        JSONArray graphs=result.optJSONArray("diagrams");
        if(graphs==null)graphs=new JSONArray();
        for(int i=0;i<Math.min(input.length(),MAX_GRAPHS)&&graphs.length()<MAX_GRAPHS;i++){
            JSONObject item=input.optJSONObject(i);
            if(item==null||!(item.opt("region") instanceof Integer))continue;
            int region=item.optInt("region");
            if(region<=start||region>end)continue;
            Diagram g=read(item);
            if(g==null)continue;
            JSONObject clean=g.json(region);
            boolean seen=false;
            for(int k=0;k<graphs.length();k++){
                JSONObject old=graphs.getJSONObject(k);
                if(Math.abs(old.optInt("region")-region)<=1&&
                    old.optString("nodes").equals(clean.optString("nodes"))&&
                    old.optString("edges").equals(clean.optString("edges")))seen=true;
            }
            if(!seen)graphs.put(clean);
        }
        if(graphs.length()>0)result.put("diagrams",graphs);
    }
    static boolean present(JSONObject doc){
        JSONArray graphs=doc.optJSONArray("diagrams");
        return graphs!=null&&graphs.length()>0;
    }
    static void markdown(StringBuilder out,JSONObject doc){
        JSONArray graphs=doc.optJSONArray("diagrams");
        if(graphs==null)return;
        for(int i=0;i<graphs.length();i++){
            Diagram g=read(graphs.optJSONObject(i));
            if(g==null)continue;
            out.append("\n## Diagram\n\n").append(FENCE).append("mermaid\nflowchart TD\n");
            for(int j=0;j<g.nodes.size();j++){
                out.append("  n").append(j+1).append("[\"");
                g.nodes.get(j).codePoints().forEach(cp->{
                    if(Character.isLetterOrDigit(cp)||" -.,:()".indexOf(cp)>=0)out.appendCodePoint(cp);
                    else out.append('#').append(cp).append(';');
                });
                out.append("\"]\n");
            }
            for(Edge e:g.edges)out.append("  n").append(e.from+1).append(e.arrow?" --> n":" --- n").append(e.to+1).append('\n');
            out.append(FENCE).append('\n');
        }
    }

    // Read only the subset emitted above, for offline Markdown and History previews.
    private static final Pattern NODE=Pattern.compile("  n([0-9]{1,2})\\[\"([^\"]{1,960})\"\\]");
    private static final Pattern EDGE=Pattern.compile("  n([0-9]{1,2}) (-->|---) n([0-9]{1,2})");
    private static final Pattern ENTITY=Pattern.compile("#([0-9]{1,7});");
    static Diagram parse(String[] lines,int start,int end){
        if(end-start>MAX_NODES+MAX_EDGES+1||start>=end||!"flowchart TD".equals(lines[start]))return null;
        Diagram g=new Diagram();
        for(int i=start+1;i<end;i++){
            Matcher node=NODE.matcher(lines[i]),edge=EDGE.matcher(lines[i]);
            if(node.matches()){
                if(Integer.parseInt(node.group(1))!=g.nodes.size()+1)return null;
                Matcher code=ENTITY.matcher(node.group(2));
                StringBuffer label=new StringBuffer();
                while(code.find()){
                    int cp=Integer.parseInt(code.group(1));
                    if(!Character.isValidCodePoint(cp))return null;
                    code.appendReplacement(label,Matcher.quoteReplacement(new String(Character.toChars(cp))));
                }
                if(!g.addNode(code.appendTail(label).toString()))return null;
            }else if(edge.matches()){
                g.connect(Integer.parseInt(edge.group(1))-1,Integer.parseInt(edge.group(3))-1,
                    edge.group(2).equals("-->")?"arrow":"line");
            }else return null;
        }
        return g.edges.isEmpty()?null:g;
    }
}
