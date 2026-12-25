package mx.punto;

import android.graphics.*;
import android.text.*;
import android.text.style.*;
import java.util.regex.*;

/** Local, non-interactive rendering of the Markdown emitted by ActionFeed. */
final class Markdown {
    private static final Pattern HEADING=Pattern.compile("^(#{1,6})\\s+(.+)$");
    private static final Pattern ITEM=Pattern.compile("^\\s*([-+*]|\\d+[.)])\\s+(?:\\[([ xX])\\]\\s+)?(.*)$");
    private static final Pattern INLINE=Pattern.compile(
        "\u0060([^\u0060]+)\u0060|\\*\\*([^*]+)\\*\\*|__([^_]+)__|~~([^~]+)~~|\\*([^*]+)\\*|(?<!\\w)_([^_]+)_(?!\\w)|\\[([^\\]]+)\\]\\([^)]*\\)");
    private static void apply(SpannableStringBuilder out,int start,Object span){
        if(out.length()>start)out.setSpan(span,start,out.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }
    static void inline(SpannableStringBuilder out,String line,ScreenTheme theme){
        Matcher match=INLINE.matcher(line);
        int offset=0;
        while(match.find()){
            out.append(line,offset,match.start());
            int start=out.length(),group=1;
            while(match.group(group)==null)group++;
            out.append(match.group(group));
            switch(group){
                case 1: apply(out,start,new TypefaceSpan("monospace"));
                        apply(out,start,new BackgroundColorSpan(theme.shade));break;
                case 2: case 3: apply(out,start,new StyleSpan(Typeface.BOLD));break;
                case 4: apply(out,start,new StrikethroughSpan());break;
                case 5: case 6: apply(out,start,new StyleSpan(Typeface.ITALIC));break;
                case 7: apply(out,start,new UnderlineSpan());break;
            }
            offset=match.end();
        }
        out.append(line,offset,line.length());
    }
    static CharSequence render(String source,int size){
        return render(source,size,ScreenTheme.LIGHT);
    }
    static CharSequence render(String source,int size,ScreenTheme theme){
        return render(source,size,theme,size*40);
    }
    static SpannableStringBuilder render(String source,int size,ScreenTheme theme,int width){
        SpannableStringBuilder out=new SpannableStringBuilder();
        boolean code=false,space=false;
        String[] lines=source.split("\\r?\\n");
        for(int i=0;i<lines.length;i++){
            String line=lines[i];
            if(!code&&line.equals(Diagram.FENCE+"mermaid")){
                int end=i+1;
                while(end<lines.length&&!lines[end].equals(Diagram.FENCE))end++;
                Diagram graph=end<lines.length?Diagram.parse(lines,i+1,end):null;
                if(graph!=null){
                    DiagramSpan.add(out,graph,size,width);
                    i=end;space=false;continue;
                }
            }
            if(line.startsWith("\u0060\u0060\u0060")){code=!code;continue;}
            if(!code&&line.trim().isEmpty()){space=true;continue;}
            if(out.length()>0){
                out.append('\n');
                if(space){
                    int at=out.length();out.append('\n');apply(out,at,new RelativeSizeSpan(.48f));
                }
            }
            space=false;
            int start=out.length();
            if(code){
                out.append(line);apply(out,start,new TypefaceSpan("monospace"));
                apply(out,start,new BackgroundColorSpan(theme.shade));continue;
            }
            Matcher heading=HEADING.matcher(line),item=ITEM.matcher(line);
            if(heading.matches()){
                int level=heading.group(1).length();
                inline(out,heading.group(2),theme);
                apply(out,start,new RelativeSizeSpan(level==1?1.75f:level==2?1.25f:1.08f));
                apply(out,start,new StyleSpan(Typeface.BOLD));
            }else if(line.startsWith("> ")){
                inline(out,line.substring(2),theme);
                apply(out,start,new QuoteSpan(theme.ink));
                apply(out,start,new LeadingMarginSpan.Standard(size/2));
            }else if(item.matches()){
                String box=item.group(2),prefix=item.group(1);
                if(box!=null)out.append(box.equals(" ")?"☐  ":"☑  ");
                else out.append(prefix.length()==1?"•  ":prefix+"  ");
                int body=out.length();
                inline(out,item.group(3),theme);
                if(box!=null&&!box.equals(" "))apply(out,body,new StrikethroughSpan());
                apply(out,start,new LeadingMarginSpan.Standard(0,size));
            }else if(line.equals("---"))out.append("────────");
            else inline(out,line,theme);
        }
        return out;
    }
}
