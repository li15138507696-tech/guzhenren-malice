import net.guzhenren.malice.hundred.HundredClock;

public class HundredClockTest {
    public static void main(String[] args) {
        HundredClock c = new HundredClock();
        no(c.tick(true));
        yes(c.start()); no(c.start());
        for(int i=0;i<24000;i++) c.tick(false);
        eq(0,c.ticks());
        for(int i=0;i<24000;i++) c.tick(true);
        eq(24000,c.ticks());
        yes(c.pause()); no(c.pause()); c.tick(true);eq(24000,c.ticks());
        yes(c.resume()); c.tick(true);eq(24001,c.ticks());
        c.setDay(100);eq(2376000,c.ticks());
        c.failFinal();no(c.tick(true));yes(c.retry());no(c.retry());
        c.complete();no(c.tick(true));yes(c.growthEnabled());no(c.retry());
        yes(c.stop());no(c.growthEnabled());eq(2376000,c.ticks());
        yes(c.start());eq(0,c.ticks());
        HundredClock restored = HundredClock.restore(c.status().name(), 120123, false);
        eq(120123,restored.ticks());yes(restored.tick(true));eq(120124,restored.ticks());
        eq(0,HundredClock.restore("broken",-3,false).ticks());
        var warning = new HundredClock();warning.start();warning.setDay(99);warning.beginFinal();
        warning.pause();warning.resume();eq(2376000,warning.ticks());
        System.out.println("HundredClockTest PASS (start, pause, offline, restore, stop, retry, complete)");
    }
    static void yes(boolean v){if(!v)throw new AssertionError("expected true");}
    static void no(boolean v){if(v)throw new AssertionError("expected false");}
    static void eq(long a,long b){if(a!=b)throw new AssertionError(a+" != "+b);}
}
