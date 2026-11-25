package net.guzhenren.malice.hundred;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.server.level.ServerPlayer;

/** Per-mode goal. Repaths at most once per 40 ticks per mob. Never breaks doors/blocks. */
public final class HundredChaseGoal extends Goal {
    private final Mob mob;
    private int cooldown;
    public HundredChaseGoal(Mob mob) {this.mob=mob;setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));}
    @Override public boolean canUse() {return HundredController.targetFor(mob)!=null;}
    @Override public boolean canContinueToUse() {return canUse();}
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        if(cooldown>0)cooldown--;
        ServerPlayer target=HundredController.targetFor(mob);
        if(target==null)return;
        mob.setTarget(target);mob.getLookControl().setLookAt(target,30,30);
        if(cooldown==0) {
            mob.getNavigation().moveTo(target,1.1);cooldown=40;
        }
        double reach=mob.getBbWidth()*.5+target.getBbWidth()*.5+1;
        if(mob.distanceToSqr(target)<=reach*reach && mob.getSensing().hasLineOfSight(target)
                && mob.tickCount%20==0)mob.doHurtTarget(target);
    }
    @Override public void stop() {mob.getNavigation().stop();mob.setTarget(null);cooldown=0;}
}
