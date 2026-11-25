package net.guzhenren.malice.hundred;

import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;

/**
 * Runs realm behaviours from the beast's own AI tick.
 *
 * <p>No flags are requested, so this goal runs alongside {@link HundredChaseGoal} instead of
 * competing for MOVE/LOOK. It never scans all entities in the level: the only queries are small
 * radius searches around the beast itself, and only on their configured intervals.
 */
public final class HundredRealmGoal extends Goal {
    private final Mob mob;
    private int age;

    public HundredRealmGoal(Mob mob) {
        this.mob = mob;
    }

    @Override public boolean canUse() {
        return !mob.level().isClientSide() && HundredSafety.marked(mob);
    }

    @Override public boolean canContinueToUse() {
        return canUse() && mob.isAlive() && !mob.isRemoved();
    }

    @Override public boolean requiresUpdateEveryTick() {
        return true;
    }

    @Override public void tick() {
        age++;
        RealmProfile.tick(mob, age);
    }
}
