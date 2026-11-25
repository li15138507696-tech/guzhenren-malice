package net.guzhenren.malice.hundred;

/** Pure rules: no world time, wall clock, registry or entity mutation. */
public final class HundredRules {
    public static final long DAY = 24000;
    public static final long FINAL_TICK = 99 * DAY;
    private HundredRules() {}
    public static int day(long ticks) { return (int)Math.min(100, Math.max(0,ticks)/DAY + 1); }
    public static int stage(int day) {
        return day <= 10 ? 0 : day <= 30 ? 1 : day <= 50 ? 2 : day <= 75 ? 3 : day <= 99 ? 4 : 5;
    }
    public static int realm(int day) {return Math.min(4,stage(day));}
    /** Whole-raid quotas. More players add lower ranks, never multiply the emperor quota. */
    public static int[] composition(int day,int total,int[] initial,int[] peak) {
        int[] counts=new int[5];int remaining=Math.max(0,total);
        int[] unlock={11,31,51,76};
        for(int rank=4;rank>=1;rank--) {
            int index=rank-1;
            if(day<unlock[index])continue;
            int start=Math.max(0,initial[index]),end=Math.max(start,peak[index]);
            int elapsed=Math.min(99,day)-unlock[index];
            int span=99-unlock[index];
            int quota=start+(int)(((long)(end-start)*elapsed+span/2)/span);
            counts[rank]=Math.min(remaining,quota);remaining-=counts[rank];
        }
        counts[0]=remaining;return counts;
    }
    public static int[] raidPlan(int day,int perWave,int finalExtra,int[] initial,int[] peak) {
        int[] counts=composition(day,2*perWave,initial,peak);
        int[] plan=new int[2*perWave+finalExtra];int at=0;
        for(int rank=0;rank<5;rank++)for(int n=0;n<counts[rank];n++)plan[at++]=rank;
        for(int n=0;n<finalExtra;n++)plan[at++]=4;
        return plan;
    }
    public static int level(int base, double difficulty, double stage, int cap) {
        double value = base * difficulty * stage;
        return (int)Math.max(1, Math.min(Math.min(300,cap), Math.round(value)));
    }
    public static int waveSize(int players, int base, int extra, int max) {
        return (int)Math.min(max, (long)base + (long)extra*Math.max(0L,(long)players-1));
    }
}
