package net.guzhenren.malice.hundred;

/** Saved state transitions; controller owns all world side effects. */
public final class HundredClock {
    public enum Status { OFF, RUNNING, PAUSED, WAIT_RETRY, COMPLETE }
    private Status status = Status.OFF;
    private long ticks;
    private boolean finalStarted;
    public Status status() { return status; }
    public long ticks() { return ticks; }
    public boolean finalStarted() { return finalStarted; }
    public boolean growthEnabled() { return status != Status.OFF; }
    public static HundredClock restore(String name, long ticks, boolean started) {
        HundredClock c = new HundredClock();
        try { c.status = Status.valueOf(name); } catch(IllegalArgumentException e) { c.status=Status.OFF; }
        c.ticks = Math.max(0,Math.min(HundredRules.FINAL_TICK,ticks));
        c.finalStarted=started;
        return c;
    }
    public boolean start() {
        if(status!=Status.OFF)return false;
        status=Status.RUNNING; ticks=0; finalStarted=false; return true;
    }
    public boolean tick(boolean eligible) {
        if(status!=Status.RUNNING || !eligible)return false;
        ticks=Math.min(HundredRules.FINAL_TICK,ticks+1);return true;
    }
    public boolean pause() {
        if(status!=Status.RUNNING)return false;
        status=Status.PAUSED; return true;
    }
    public boolean resume() {
        if(status!=Status.PAUSED)return false;
        if(finalStarted)failFinal();else status=Status.RUNNING;return true;
    }
    public boolean stop() {
        if(status==Status.OFF)return false;
        status=Status.OFF; return true;
    }
    public void setDay(int day) {
        if(day<1||day>100)throw new IllegalArgumentException("day 1..100");
        ticks=(day-1)*HundredRules.DAY;finalStarted=false;
        if(status==Status.WAIT_RETRY)status=Status.PAUSED;
    }
    public void beginFinal() { finalStarted=true; }
    public void failFinal() { finalStarted=true; ticks=HundredRules.FINAL_TICK;status=Status.WAIT_RETRY; }
    public boolean retry() {
        if(status!=Status.WAIT_RETRY)return false;
        finalStarted=false;status=Status.RUNNING;return true;
    }
    public void complete() { finalStarted=true;ticks=HundredRules.FINAL_TICK;status=Status.COMPLETE; }
}
