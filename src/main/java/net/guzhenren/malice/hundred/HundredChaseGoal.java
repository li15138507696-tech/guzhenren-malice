package net.guzhenren.malice.hundred;

import java.util.EnumSet;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.server.level.ServerPlayer;

/** One registered MOVE/LOOK slot. Keeps the terminal boss on its original chase. */
public final class HundredChaseGoal extends Goal {
    private final Mob mob;
    private final HundredInstinctGoal tactics;
    private boolean runningTactics;
    private int cooldown;
    private Path legacyPath;
    public HundredChaseGoal(Mob mob) {
        this.mob=mob;
        this.tactics=mob instanceof PathfinderMob pathfinder && !HundredFinalBoss.isBoss(mob)
                ? new HundredInstinctGoal(pathfinder) : null;
        setFlags(EnumSet.of(Flag.MOVE,Flag.LOOK));
    }
    HundredInstinctGoal tactics() {return tactics;}
    private boolean useTactics() {return tactics!=null && HundredConfig.INSTINCT_RAID.get();}
    private boolean legacyExempt() {return !HundredFinalBoss.isBoss(mob) && HundredInstinctEcology.protectedEntity(mob);}
    private boolean legacyAllowed() {
        return !legacyExempt() && HundredController.targetFor(mob)!=null;
    }
    @Override public boolean canUse() {return useTactics()?tactics.canUse():legacyAllowed();}
    @Override public boolean canContinueToUse() {
        return useTactics()==runningTactics
                && (runningTactics?tactics.canContinueToUse():legacyAllowed());
    }
    @Override public void start() {
        runningTactics=useTactics();
        if(runningTactics)tactics.start();
    }
    @Override public boolean requiresUpdateEveryTick() {return true;}
    @Override public void tick() {
        if(runningTactics){tactics.tick();return;}
        if(legacyExempt())return;
        if(cooldown>0)cooldown--;
        ServerPlayer target=HundredController.targetFor(mob);
        if(target==null)return;
        mob.setTarget(target);mob.getLookControl().setLookAt(target,30,30);
        if(cooldown==0) {
            if(mob.getNavigation().moveTo(target,1.1))legacyPath=mob.getNavigation().getPath();
            cooldown=40;
        }
        double reach=mob.getBbWidth()*.5+target.getBbWidth()*.5+1;
        if(!mob.isBaby() && mob.distanceToSqr(target)<=reach*reach && mob.getSensing().hasLineOfSight(target)
                && mob.tickCount%20==0)mob.doHurtTarget(target);
    }
    @Override public void stop() {
        if(runningTactics){tactics.stop();runningTactics=false;return;}
        if(!legacyExempt()){
            mob.getNavigation().stop();mob.setTarget(null);
        } else if(legacyPath!=null && mob.getNavigation().getPath()==legacyPath)mob.getNavigation().stop();
        legacyPath=null;
        cooldown=0;
    }
}
