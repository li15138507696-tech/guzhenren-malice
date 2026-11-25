import net.guzhenren.malice.hundred.HundredBossQueue;
import java.util.*;

public class HundredBossQueueTest {
    public static void main(String[] args) {
        var q=new HundredBossQueue<String>(8,2,100);
        List<Integer> hits=new ArrayList<>();
        for(int i=0;i<8;i++){final int n=i;if(!q.add("raid-a",0,1,()->hits.add(n)))throw new AssertionError();}
        if(q.add("raid-a",0,1,()->{}))throw new AssertionError("unbounded queue");
        q.tick(0,k->true,(k,r)->r.run());
        if(!hits.isEmpty())throw new AssertionError("ran early");
        q.tick(1,k->true,(k,r)->r.run());
        if(!hits.equals(List.of(0,1))||q.size()!=6)throw new AssertionError("per-tick budget/order");
        q.tick(2,k->false,(k,r)->r.run());
        if(q.size()!=0||hits.size()!=2)throw new AssertionError("cancelled raid callback escaped");
        if(q.add("raid-b",2,101,()->{}))throw new AssertionError("unbounded lifetime");
        q.add("raid-b",2,1,()->q.add("raid-b",3,0,()->hits.add(10)));
        q.tick(3,k->true,(k,r)->{if(!k.equals("raid-b"))throw new AssertionError();r.run();});
        if(hits.size()!=2)throw new AssertionError("recursive work ran in same tick");
        q.tick(4,k->true,(k,r)->r.run());
        if(!hits.equals(List.of(0,1,10)))throw new AssertionError("nested callback missing");
        q.clear();if(q.size()!=0)throw new AssertionError();
        System.out.println("HundredBossQueueTest PASS (budget, order, cancellation, lifetime, recursion)");
    }
}
