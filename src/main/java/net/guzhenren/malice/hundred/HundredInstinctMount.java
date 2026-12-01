package net.guzhenren.malice.hundred;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BooleanSupplier;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.goal.AvoidEntityGoal;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/** Attaches per-entity goals and forwards local damage evidence, without a world scan. */
public final class HundredInstinctMount {
    // Marked raids keep the existing scheduler priority.
    static final int TACTICAL_PRIORITY = -1;
    private static final int PROTECT_TICKS = 60;
    private record JuvenileHit(WeakReference<LivingEntity> attacker, long expiresAt) {}
    // Both keys and attacker references must stay weak on a shared integrated server.
    private static final Map<PathfinderMob, JuvenileHit> JUVENILE_HITS = new WeakHashMap<>();

    private HundredInstinctMount() {}

    static int wildMovePriority(GoalSelector nativeGoals) {
        // Yield to explicitly registered shelter/avoidance/panic movement, not every
        // wander/melee goal. A blanket lower priority would suppress wounded zombies.
        int priority = TACTICAL_PRIORITY;
        for (var wrapped : nativeGoals.getAvailableGoals()) {
            Goal nativeGoal = wrapped.getGoal();
            if (wrapped.getFlags().contains(Goal.Flag.MOVE)
                    && (nativeGoal instanceof FleeSunGoal || nativeGoal instanceof PanicGoal
                        || nativeGoal instanceof AvoidEntityGoal<?>)) {
                int safety = wrapped.getPriority();
                priority = Math.max(priority, safety == Integer.MAX_VALUE ? safety : safety + 1);
            }
        }
        return priority;
    }

    static Goal wildSensingGoal(BooleanSupplier active, Runnable observe, Runnable reset) {
        return new Goal() {
            private boolean running;

            @Override public boolean canUse() { return active.getAsBoolean(); }
            @Override public boolean canContinueToUse() { return canUse(); }
            @Override public boolean requiresUpdateEveryTick() { return true; }
            @Override public void start() { running = true; }
            @Override public void tick() {
                // Vanilla alternates full selector passes with ticks of running goals;
                // do not wait another full pass to notice taming or a native order.
                if (canUse()) {
                    running = true;
                    observe.run();
                } else stop();
            }
            @Override public void stop() {
                if (running) {
                    running = false;
                    reset.run();
                }
            }
        };
    }

    static boolean nativeBeast(PathfinderMob mob) {
        return BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace().equals("guzhenren");
    }

    /** Used at every goal start/continue (including after taming or command changes). */
    public static boolean active(PathfinderMob mob) {
        return mob.isAlive() && enabledFor(mob);
    }

    private static boolean enabledFor(PathfinderMob mob) {
        if (!(mob.level() instanceof ServerLevel) || mob.isRemoved() || mob.isNoAi()) {
            return false;
        }
        if (HundredSafety.marked(mob)) {
            return HundredConfig.INSTINCT_RAID.get() && HundredController.instinctRaidActive(mob)
                    && !HundredInstinctEcology.protectedEntity(mob);
        }
        if (!HundredState.get(((ServerLevel)mob.level()).getServer()).clock.growthEnabled()
                || mob.isBaby() && !HundredInstinctEcology.protectedJuvenile(mob)) return false;
        return (nativeBeast(mob) ? HundredConfig.INSTINCT_NATIVE_WILD : HundredConfig.INSTINCT_OTHER_WILD).get()
                && HundredInstinctEcology.eligible(mob) && !HundredInstinctEcology.protectedEntity(mob);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void join(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || !(event.getEntity() instanceof PathfinderMob mob)
                || HundredSafety.marked(mob) || !HundredInstinctEcology.eligible(mob)) return;
        // Attach before consulting transient exemptions; a dismounted/released unit can resume wild behaviour.
        if (goal(mob) == null) {
            var tactical = new HundredInstinctGoal(mob);
            // The observer has no selector flags and is inserted before the MOVE goal.
            mob.goalSelector.addGoal(0, tactical.wildSenses());
            mob.goalSelector.addGoal(wildMovePriority(mob.goalSelector), tactical);
        }
    }

    @SubscribeEvent
    public static void leave(EntityLeaveLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel) || !(event.getEntity() instanceof PathfinderMob mob)) return;
        JUVENILE_HITS.remove(mob);
        HundredInstinctGoal goal = goal(mob);
        if (goal == null) return;
        if (!HundredSafety.marked(mob)) {
            mob.goalSelector.removeGoal(goal.wildSenses());
            mob.goalSelector.removeGoal(goal);
        }
        goal.dispose();
    }

    private static HundredInstinctGoal goal(PathfinderMob mob) {
        for (var wrapped : mob.goalSelector.getAvailableGoals()) {
            if (wrapped.getGoal() instanceof HundredInstinctGoal goal) return goal;
            if (wrapped.getGoal() instanceof HundredChaseGoal chase) return chase.tactics();
        }
        return null;
    }

    @SubscribeEvent
    public static void juvenileHurt(LivingDamageEvent.Post event) {
        if (event.getNewDamage() <= 0 || !(event.getEntity() instanceof PathfinderMob baby)
                || !baby.isBaby() || !(baby.level() instanceof ServerLevel)
                || !(event.getSource().getEntity() instanceof LivingEntity attacker) || attacker == baby
                || !enabledFor(baby)) return;
        JUVENILE_HITS.put(baby, new JuvenileHit(new WeakReference<>(attacker), baby.level().getGameTime() + PROTECT_TICKS));
    }

    /** Read by nearby adults during their ordinary staggered sample. No damage-time area query. */
    static LivingEntity juvenileAttacker(PathfinderMob baby) {
        JuvenileHit hit = JUVENILE_HITS.get(baby);
        if (hit == null) return null;
        LivingEntity attacker = hit.attacker().get();
        if (baby.level().getGameTime() >= hit.expiresAt()
                || attacker == null || !attacker.isAlive() || attacker.level() != baby.level()) {
            JUVENILE_HITS.remove(baby);
            return null;
        }
        return attacker;
    }

    static long juvenileHurtStamp(PathfinderMob baby) {
        JuvenileHit hit = JUVENILE_HITS.get(baby);
        return hit == null ? Long.MIN_VALUE : hit.expiresAt() - PROTECT_TICKS;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void target(LivingChangeTargetEvent event) {
        if (!(event.getEntity() instanceof PathfinderMob mob) || !(mob.level() instanceof ServerLevel)) return;
        HundredInstinctGoal goal = goal(mob);
        if (goal!=null && event.getTargetType()==LivingChangeTargetEvent.LivingTargetType.MOB_TARGET)
            goal.targetWriteOpened(event,event.getOriginalAboutToBeSetTarget());
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target == null || !active(mob)) return;
        if (mob.isBaby()) { event.setCanceled(true); return; }
        if (goal != null && !goal.allowsTargetChange(target)) event.setCanceled(true);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void acceptedTarget(LivingChangeTargetEvent event) {
        // The exemption may already have started when native AI or RTS writes the new target.
        if (event.isCanceled() || event.getTargetType()!=LivingChangeTargetEvent.LivingTargetType.MOB_TARGET
                || !(event.getEntity() instanceof PathfinderMob mob) || !(mob.level() instanceof ServerLevel)) return;
        HundredInstinctGoal goal=goal(mob);
        if (goal!=null) goal.targetWriteAccepted(event,event.getNewAboutToBeSetTarget());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void attack(LivingIncomingDamageEvent event) {
        if (event.getSource().getEntity() instanceof PathfinderMob mob && mob.isBaby() && active(mob)) {
            event.setCanceled(true);
        }
    }
}
