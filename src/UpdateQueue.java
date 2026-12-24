package mx.punto;

import java.util.LinkedHashMap;
import java.util.Map;

/** Main-thread scheduling. Editing a note moves only that note's deadline. */
final class UpdateQueue {
    private final LinkedHashMap<Integer,Long> due=new LinkedHashMap<>();
    static final long PAUSE=5000;
    void add(int id,long time){due.putIfAbsent(id,time);}
    void edit(int id,long now,long delay){due.put(id,now+delay);}
    void now(int id,long time){due.put(id,time);}
    void remove(int id){due.remove(id);}
    boolean contains(int id){return due.containsKey(id);}
    int size(){return due.size();}
    boolean isEmpty(){return due.isEmpty();}
    int next(){
        int id=0;long earliest=Long.MAX_VALUE;
        for(Map.Entry<Integer,Long> e:due.entrySet()){
            if(e.getValue()<earliest){earliest=e.getValue();id=e.getKey();}
        }
        return id;
    }
    long delay(long now){
        if(isEmpty())return Long.MAX_VALUE;
        return Math.max(0,due.get(next())-now);
    }
}
