package mx.punto;

import java.util.*;

/** Only account-visible IDs selected by the user or the shipped defaults can receive ink. */
final class ModelPolicy {
    static final String LUNA="gpt-6-luna",TERRA="gpt-6.1-terra",ASTRA="gpt-6.3-astra";
    static final int ROUTER=0,VISUAL=1,REASONING=2;
    static final String[] DEFAULTS={LUNA,TERRA,ASTRA};
    static final String[] LABELS={"Router","Visual","Reasoning"};
    final List<String> available;
    final String[] selected;

    ModelPolicy(Collection<String> listed,String[] choices){
        available=Collections.unmodifiableList(new ArrayList<>(new LinkedHashSet<>(listed)));
        selected=choices.clone();
    }
    static boolean eligible(String id,String visibility,boolean imageCompatible){
        return "list".equals(visibility)&&imageCompatible&&id.matches("[a-zA-Z0-9][a-zA-Z0-9._:/-]{0,127}");
    }
    boolean usable(int role){
        return available.contains(selected[role]);
    }
    static int role(String decision){
        if("visual".equals(decision))return VISUAL;
        if("reasoning".equals(decision))return REASONING;
        return ROUTER;
    }
    String specialist(int role){
        if(role==ROUTER||!usable(ROUTER)||!usable(role)||selected[role].equals(selected[ROUTER]))return null;
        return selected[role];
    }
    static String effort(String id){
        if(LUNA.equals(id))return "none";
        if(TERRA.equals(id))return "low";
        if(ASTRA.equals(id))return "medium";
        return null; // Let other models use their own defaults.
    }
}
