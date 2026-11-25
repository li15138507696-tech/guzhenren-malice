package net.guzhenren.malice.hundred;

/** Pure ten-day permanent growth rules. */
public final class RewardRules {
    private RewardRules() {}
    public static boolean due(int day,int lastDay) {
        return day>=10&&day<=100&&day%10==0&&day>lastDay;
    }
    public static double grow(double value) {
        double next=value+value*.1;
        if(!Double.isFinite(value)||value<0||!Double.isFinite(next))
            throw new IllegalArgumentException("invalid percentage reward value: "+value);
        return next;
    }
    /** Stable field order breaks ties; only one positive path can win. */
    public static int highest(double[] values) {
        int best=-1;double max=0;
        for(int i=0;i<values.length;i++) {
            if(!Double.isFinite(values[i])||values[i]<0)throw new IllegalArgumentException("invalid dao marks");
            if(values[i]>max){max=values[i];best=i;}
        }
        return best;
    }
}
