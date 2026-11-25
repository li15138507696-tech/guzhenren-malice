package net.guzhenren.malice.hundred;

import java.util.*;
import java.util.function.*;

/** Bounded, stable scheduler. Tokens are validated before every callback, including nested work. */
public final class HundredBossQueue<K> {
    private record Work<K>(K key,long due,long order,Runnable action) {}
    private final PriorityQueue<Work<K>> work=new PriorityQueue<>(Comparator.<Work<K>>comparingLong(Work::due).thenComparingLong(Work::order));
    private final int capacity,budget,maxDelay;
    private long sequence;
    public HundredBossQueue(int capacity,int budget,int maxDelay){this.capacity=capacity;this.budget=budget;this.maxDelay=maxDelay;}
    public boolean add(K key,long now,int delay,Runnable action){
        if(work.size()>=capacity||delay>maxDelay)return false;
        work.add(new Work<>(key,now+Math.max(1,delay),sequence++,action));return true;
    }
    public void tick(long now,Predicate<K> valid,BiConsumer<K,Runnable> run) {
        work.removeIf(w->!valid.test(w.key));
        for(int n=0;n<budget&&!work.isEmpty()&&work.peek().due<=now;n++){
            Work<K> w=work.poll();if(valid.test(w.key))run.accept(w.key,w.action);
        }
    }
    public int size(){return work.size();}
    public void clear(){work.clear();}
}
