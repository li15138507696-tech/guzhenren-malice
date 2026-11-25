import net.guzhenren.malice.hundred.HundredPhases;

public class HundredPhasesTest {
    public static void main(String[] args) {
        int[] last=HundredPhases.DEFAULT_LAST_DAYS;

        // Phase boundaries: 1..20 / 21..40 / 41..60 / 61..80 / 81..100.
        eq(1,HundredPhases.phase(1,last));eq(1,HundredPhases.phase(10,last));eq(1,HundredPhases.phase(20,last));
        eq(2,HundredPhases.phase(21,last));eq(2,HundredPhases.phase(40,last));
        eq(3,HundredPhases.phase(41,last));eq(3,HundredPhases.phase(60,last));
        eq(4,HundredPhases.phase(61,last));eq(4,HundredPhases.phase(80,last));
        eq(5,HundredPhases.phase(81,last));eq(5,HundredPhases.phase(99,last));eq(5,HundredPhases.phase(100,last));
        // Out-of-range days clamp instead of throwing.
        eq(1,HundredPhases.phase(0,last));eq(1,HundredPhases.phase(-5,last));eq(5,HundredPhases.phase(999,last));

        // Boundaries are configurable in any monotone shape.
        eq(1,HundredPhases.phase(5,new int[]{5,10,15,20}));
        eq(5,HundredPhases.phase(21,new int[]{5,10,15,20}));

        // Every default weight row is non-negative and non-empty; totals are sane.
        for(int p=0;p<5;p++) {
            int[] w=HundredPhases.DEFAULT_WEIGHTS[p];
            eq(5,w.length);
            int sum=0;
            for(int v:w) { if(v<0)throw new AssertionError("negative default weight in phase "+(p+1)); sum+=v; }
            if(sum==0)throw new AssertionError("empty default weights in phase "+(p+1));
        }
        // Lower ranks only ever lose share and the top rank only ever gains it; individual
        // middle ranks may be rebalanced between phases (rank1 peaks at phase 3, not phase 5).
        for(int p=1;p<5;p++) {
            if(HundredPhases.DEFAULT_WEIGHTS[p][0]>HundredPhases.DEFAULT_WEIGHTS[p-1][0])
                throw new AssertionError("normal share rose from phase "+p+" to "+(p+1));
            if(HundredPhases.DEFAULT_WEIGHTS[p][4]<HundredPhases.DEFAULT_WEIGHTS[p-1][4])
                throw new AssertionError("emperor share fell from phase "+p+" to "+(p+1));
            int prevHigh=0, high=0;
            for(int rank=1;rank<5;rank++) { prevHigh+=HundredPhases.DEFAULT_WEIGHTS[p-1][rank]; high+=HundredPhases.DEFAULT_WEIGHTS[p][rank]; }
            if(high<prevHigh)throw new AssertionError("king-or-above share fell from phase "+p+" to "+(p+1));
        }
        // Phase 1 must be pure normal beasts, and the last phase must still be dominated by
        // low ranks so the late game keeps a swarm feel instead of six emperors.
        eq(100,HundredPhases.DEFAULT_WEIGHTS[0][0]);
        if(HundredPhases.DEFAULT_WEIGHTS[4][4]>HundredPhases.DEFAULT_WEIGHTS[4][0])
            throw new AssertionError("final phase weights collapse into emperor spam");

        // mix(): exact split, deterministic, tie-break to the lower rank.
        int[] w=HundredPhases.DEFAULT_WEIGHTS[4];           // 10/25/30/25/10
        int[] m=HundredPhases.mix(16,w);
        eq(16,sum(m));
        eq(2,m[0]);eq(4,m[1]);eq(5,m[2]);eq(4,m[3]);eq(1,m[4]);
        eq(100,HundredPhases.mix(100,new int[]{100,0,0,0,0})[0]);
        eq(0,HundredPhases.mix(0,w)[0]);eq(0,sum(HundredPhases.mix(0,w)));
        // Zero weight everywhere degrades to all-normal instead of dropping the raid.
        eq(7,HundredPhases.mix(7,new int[]{0,0,0,0,0})[0]);
        // Negative weights are ignored, not propagated.
        eq(7,sum(HundredPhases.mix(7,new int[]{-5,0,0,0,0})));
        // Determinism: repeated calls agree.
        if(!java.util.Arrays.equals(m,HundredPhases.mix(16,w)))throw new AssertionError("mix is not deterministic");
        // A 2-beast raid at phase 5 keeps both beasts (one emperor, one normal) rather than emptying ranks.
        int[] tiny=HundredPhases.mix(2,w);
        eq(2,sum(tiny));

        // plan(): ascending ranks, then the terminal extra emperors at the tail.
        int[] plan=HundredPhases.plan(16,w,2);
        eq(18,plan.length);
        int lastAscending=-1;boolean ascending=true;
        for(int i=0;i<16;i++) { if(plan[i]<lastAscending)ascending=false; lastAscending=plan[i]; }
        if(!ascending)throw new AssertionError("beast section is not rank-ascending");
        eq(4,plan[16]);eq(4,plan[17]);
        eq(0,HundredPhases.plan(4,new int[]{100,0,0,0,0},0)[3]);
        // Every plan entry is a real realm index.
        for(int realm:plan) if(realm<0||realm>4)throw new AssertionError("plan entry outside 0..4");

        // intervalDays(): clamped lookup.
        eq(6,HundredPhases.intervalDays(1,HundredPhases.DEFAULT_INTERVAL_DAYS));
        eq(5,HundredPhases.intervalDays(2,HundredPhases.DEFAULT_INTERVAL_DAYS));
        eq(4,HundredPhases.intervalDays(4,HundredPhases.DEFAULT_INTERVAL_DAYS));
        eq(3,HundredPhases.intervalDays(5,HundredPhases.DEFAULT_INTERVAL_DAYS));
        eq(6,HundredPhases.intervalDays(0,HundredPhases.DEFAULT_INTERVAL_DAYS));
        eq(3,HundredPhases.intervalDays(9,HundredPhases.DEFAULT_INTERVAL_DAYS));

        // parse(): malformed input falls back, valid input wins.
        int[] fallback={1,2,3,4,5};
        eq(70,HundredPhases.parse("70,28,2,0,0",fallback)[0]);
        eq(28,HundredPhases.parse(" 70 , 28 , 2 , 0 , 0 ",fallback)[1]);
        if(!java.util.Arrays.equals(fallback,HundredPhases.parse("70,28,2",fallback)))throw new AssertionError("short list must fall back");
        if(!java.util.Arrays.equals(fallback,HundredPhases.parse("70,28,2,0,0,0",fallback)))throw new AssertionError("long list must fall back");
        if(!java.util.Arrays.equals(fallback,HundredPhases.parse("70,x,2,0,0",fallback)))throw new AssertionError("non-numeric must fall back");
        if(!java.util.Arrays.equals(fallback,HundredPhases.parse("70,-1,2,0,0",fallback)))throw new AssertionError("negative must fall back");
        if(!java.util.Arrays.equals(fallback,HundredPhases.parse("0,0,0,0,0",fallback)))throw new AssertionError("all-zero must fall back");
        if(!java.util.Arrays.equals(fallback,HundredPhases.parse(null,fallback)))throw new AssertionError("null must fall back");

        eq("10/25/30/25/10",HundredPhases.describe(w));
        System.out.println("HundredPhasesTest PASS phase boundaries, monotone weights, largest-remainder mix, ascending plan, interval clamp, weight parsing");
    }
    private static int sum(int[] v) {int s=0;for(int x:v)s+=x;return s;}
    private static void eq(int a,int b) {if(a!=b)throw new AssertionError("expected "+a+" but was "+b);}
    private static void eq(String a,String b) {if(!a.equals(b))throw new AssertionError("expected "+a+" but was "+b);}
}
