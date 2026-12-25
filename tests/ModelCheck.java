package mx.punto;

import java.util.*;
import static mx.punto.ModelPolicy.*;

final class ModelCheck {
    static void run(){
        assert eligible("fixture-future","list",true);
        assert !eligible("fixture-future","hide",true);
        assert !eligible("other","list",false);
        assert !eligible("bad\nid","list",true);
        assert "none".equals(effort(LUNA))&&"low".equals(effort(TERRA))&&"medium".equals(effort(ASTRA));
        assert effort("fixture-future")==null;
        List<String> all=Arrays.asList(LUNA,TERRA,ASTRA,"fixture-future");
        ModelPolicy p=new ModelPolicy(all,DEFAULTS);
        assert p.usable(ROUTER)&&LUNA.equals(p.selected[ROUTER]);
        assert TERRA.equals(p.specialist(role("visual")))&&ASTRA.equals(p.specialist(role("reasoning")));
        for(String s:new String[]{"keep",ASTRA,"fixture-future","reasoning\n","",null})
            assert p.specialist(role(s))==null;
        for(int mask=0;mask<16;mask++){
            List<String> available=new ArrayList<>();
            for(int i=0;i<all.size();i++)if((mask&(1<<i))!=0)available.add(all.get(i));
            p=new ModelPolicy(available,new String[]{"fixture-future",LUNA,""});
            assert p.usable(ROUTER)==((mask&8)!=0);
            assert (p.specialist(VISUAL)!=null)==((mask&9)==9);
            assert p.specialist(REASONING)==null;
            p.selected[VISUAL]=p.selected[ROUTER];
            assert p.specialist(VISUAL)==null;
        }
        System.out.println("PASS: 16 account catalogs, future router, disabled and duplicate specialists");
    }
}
