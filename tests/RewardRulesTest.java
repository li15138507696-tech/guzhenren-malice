import net.guzhenren.malice.hundred.RewardRules;

public final class RewardRulesTest {
    public static void main(String[] args) {
        for(int day=1;day<=100;day++)
            check(RewardRules.due(day,0)==(day%10==0),"only ten-day boundaries: "+day);
        check(!RewardRules.due(10,10)&&!RewardRules.due(10,20),"repeats and rewinds blocked");
        check(!RewardRules.due(0,0)&&!RewardRules.due(110,100),"outside challenge blocked");
        close(110,RewardRules.grow(100));close(121,RewardRules.grow(RewardRules.grow(100)));
        close(.55,RewardRules.grow(.5));close(0,RewardRules.grow(0));
        for(double value:new double[]{Double.NaN,Double.POSITIVE_INFINITY,-1,Double.MAX_VALUE}) {
            boolean rejected=false;try {RewardRules.grow(value);}catch(IllegalArgumentException ex){rejected=true;}
            check(rejected,"invalid growth rejected: "+value);
        }
        check(RewardRules.highest(new double[]{2,90,7})==1,"highest path selected");
        check(RewardRules.highest(new double[]{90,90,7})==0,"ties choose first only");
        check(RewardRules.highest(new double[]{0,0})==-1,"zero has no reward path");
        boolean rejected=false;try{RewardRules.highest(new double[]{1,Double.NaN});}catch(IllegalArgumentException ex){rejected=true;}
        check(rejected,"invalid dao rejected");
        System.out.println("RewardRulesTest PASS (ten-day boundaries, compounding, highest path, zero, invalid state)");
    }
    private static void close(double expected,double actual){check(Math.abs(expected-actual)<1e-9,"expected "+expected+" got "+actual);}
    private static void check(boolean value,String message){if(!value)throw new AssertionError(message);}
}
