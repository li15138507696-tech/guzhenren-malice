import net.guzhenren.malice.hundred.HundredRules;
import net.guzhenren.malice.hundred.HundredRealms;

public class HundredRulesTest {
    public static void main(String[] args) {
        if(!HundredRealms.pool(0).containsAll(java.util.List.of("tu_lang","bao")))throw new AssertionError("audited normal pool missing earth wolf/leopard");
        int[] tierCounts={21,17,17,19,17};
        var unique=new java.util.HashSet<String>();
        for(int rank=0;rank<5;rank++) {
            eq(tierCounts[rank],HundredRealms.catalogue(rank).size());
            for(String id:HundredRealms.catalogue(rank)) {
                if(!unique.add(id))throw new AssertionError("duplicate beast tier "+id);
                eq(rank,HundredRealms.rank(id));eq(rank,HundredRealms.rank("guzhenren:"+id));
            }
            for(String id:HundredRealms.pool(rank))eq(rank,HundredRealms.rank(id));
        }
        eq(91,unique.size());eq(0,HundredRealms.rank("huli_0"));eq(0,HundredRealms.rank("huli_1"));
        eq(4,HundredRealms.rank("hunshou"));eq(1,HundredRealms.rank("hu"));
        eq(3,HundredRealms.rank("biao"));eq(3,HundredRealms.rank("jinrenwanghu"));
        eq(3,HundredRealms.rank("dilaoleiguantoulang"));
        eq(-1,HundredRealms.rank("ling_hu_hei_dong"));eq(-1,HundredRealms.rank("tieguanyingxuying"));
        eq(-1,HundredRealms.rank("minecraft:bao"));eq(-1,HundredRealms.rank("missing_beast"));
        eq(1, HundredRules.day(0));
        eq(1, HundredRules.day(23999));
        eq(2, HundredRules.day(24000));
        eq(100, HundredRules.day(Long.MAX_VALUE));
        int[] days = {1,10,11,30,31,50,51,75,76,99,100};
        int[] stages = {0,0,1,1,2,2,3,3,4,4,5};
        for (int i=0;i<days.length;i++) eq(stages[i], HundredRules.stage(days[i]));
        int[] realms={0,0,1,1,2,2,3,3,4,4,4};
        for(int i=0;i<days.length;i++)eq(realms[i],HundredRules.realm(days[i]));
        eq(12, HundredRules.level(20, 1, .6, 300));
        eq(300, HundredRules.level(200, 2.2, 2, 300));
        eq(100, HundredRules.level(200, 2.2, 2, 100));
        eq(300, HundredRules.level(Integer.MAX_VALUE, Double.MAX_VALUE, 2, 300));
        eq(8, HundredRules.waveSize(1,8,4,24));
        eq(12, HundredRules.waveSize(2,8,4,24));
        eq(24, HundredRules.waveSize(20,8,4,24));
        eq(24, HundredRules.waveSize(Integer.MAX_VALUE,8,4,24));
        int[] initial={2,1,1,1},peak={10,6,3,2};
        int[] first=HundredRules.composition(76,16,initial,peak);
        int[] expected={1,8,4,2,1};
        for(int i=0;i<5;i++)eq(expected[i],first[i]);
        for(int day=1;day<=100;day++)for(int size=2;size<=48;size++) {
            int[] counts=HundredRules.composition(day,size,initial,peak);
            eq(size,java.util.Arrays.stream(counts).sum());
            for(int r=0;r<5;r++)if(r>HundredRules.realm(day))eq(0,counts[r]);
            int[] plan=HundredRules.raidPlan(day,size/2,0,initial,peak);
            eq(size/2*2,plan.length);
            for(int i=1;i<plan.length;i++)if(plan[i]<plan[i-1])throw new AssertionError("leader must arrive later");
        }
        eq(1,HundredRules.composition(76,48,initial,peak)[4]);
        eq(1,HundredRules.composition(87,48,initial,peak)[4]);
        eq(2,HundredRules.composition(88,48,initial,peak)[4]);
        eq(2,HundredRules.composition(99,48,initial,peak)[4]);
        eq(4,java.util.Arrays.stream(HundredRules.raidPlan(100,8,2,initial,peak)).filter(r->r==4).count());
        System.out.println("HundredRulesTest PASS (91 native tiers/effect exclusions, stages, cap, mixed quotas, unlocks, late leaders)");
    }
    static void eq(long expected, long actual) {
        if(expected!=actual) throw new AssertionError(expected+" != "+actual);
    }
}
