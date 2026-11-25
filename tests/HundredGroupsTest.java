import java.util.*;
import net.guzhenren.malice.hundred.HundredGroups;
public class HundredGroupsTest {
    public static void main(String[] args) {
        var a = new HundredGroups.Member(new UUID(0,1),"a",0,0,0,10);
        var b = new HundredGroups.Member(new UUID(0,2),"a",90,0,0,0);
        var c = new HundredGroups.Member(new UUID(0,3),"a",180,0,0,0);
        var d = new HundredGroups.Member(new UUID(0,4),"b",0,0,0,3);
        var groups = HundredGroups.group(List.of(a,b,c,d),96);
        if(groups.size()!=2||groups.stream().noneMatch(g->g.size()==3))throw new AssertionError("connected groups");
        if(!HundredGroups.oldest(groups).get(0).id().equals(d.id()))throw new AssertionError("oldest group uses most recent member record");
        var edge = new HundredGroups.Member(new UUID(0,5),"a",96,0,0,0);
        if(HundredGroups.group(List.of(a,edge),96).size()!=1)throw new AssertionError("96 inclusive");
        System.out.println("HundredGroupsTest PASS (dimensions, transitive distance, fairness, edge)");
    }
}
