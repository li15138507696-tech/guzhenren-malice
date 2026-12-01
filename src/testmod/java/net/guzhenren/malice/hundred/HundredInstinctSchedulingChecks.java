package net.guzhenren.malice.hundred;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.GoalSelector;
import net.minecraft.world.entity.ai.goal.PanicGoal;
import static net.guzhenren.malice.hundred.BeastInstinctRules.State.*;

/** Offline regression using the actual Minecraft 1.21.1 selector, not a simulated scheduler. */
public final class HundredInstinctSchedulingChecks {
    private HundredInstinctSchedulingChecks() {}

    public static void main(String[] args) {
        List<String> failures = new ArrayList<>();
        exercise("native priority-3 safety can preempt tactical MOVE", failures, HundredInstinctSchedulingChecks::survival);
        exercise("ordinary vanilla melee does not block justified tactical movement", failures, HundredInstinctSchedulingChecks::genericCombat);
        exercise("peaceful motion is demand-based", failures, HundredInstinctSchedulingChecks::movementDemand);
        exercise("flag-free observer keeps ticking while native MOVE/LOOK are locked", failures, HundredInstinctSchedulingChecks::observer);
        if (!failures.isEmpty()) throw new AssertionError(String.join("\n", failures));
        System.out.println("HUNDRED_INSTINCT_SCHEDULING SUMMARY PASS (real MC GoalSelector; no world)");
    }

    private static void survival() {
        GoalSelector selector = new GoalSelector(() -> InactiveProfiler.INSTANCE);
        var wouldFleeSun = new AtomicBoolean();
        var tactical = new MovementProbe(() -> true);
        var sun = new SurvivalProbe(wouldFleeSun::get);
        // A real vanilla PanicGoal subtype with no-world fake triggers exercises the registered
        // survival type check. Skeleton FleeSunGoal has the same native MOVE priority 3.
        selector.addGoal(3, sun);
        selector.addGoal(HundredInstinctMount.wildMovePriority(selector), tactical);
        selector.tick();
        check(running(selector, tactical) && !running(selector, sun), "the tactic can move before native safety engages");
        int tacticalTicks = tactical.ticks;
        wouldFleeSun.set(true);
        selector.tick();
        check(running(selector, sun) && !running(selector, tactical) && tactical.ticks == tacticalTicks,
                "daylight survival must interrupt the already-running tactic, not just win initial insertion");
        wouldFleeSun.set(false);
        selector.tick();
        check(running(selector, tactical), "tactical movement resumes when native safety finishes");
    }

    private static void genericCombat() {
        GoalSelector selector = new GoalSelector(() -> InactiveProfiler.INSTANCE);
        var hurt = new AtomicBoolean();
        var stockMelee = new MovementProbe(() -> true);
        var tactical = new MovementProbe(() -> HundredInstinctGoal.needsWildMovement(
                hurt.get() ? PANIC_FLEE : IDLE_PACK, false, hurt.get(), false, false, 8));
        selector.addGoal(2, stockMelee); // Zombie's vanilla priority-2 melee slot.
        selector.addGoal(HundredInstinctMount.wildMovePriority(selector), tactical);
        selector.tick();
        check(running(selector, stockMelee) && !running(selector, tactical), "idle ambience does not lock movement");
        hurt.set(true);
        selector.tick();
        check(running(selector, tactical) && !running(selector, stockMelee), "legitimate panic can interrupt ordinary melee");
        hurt.set(false);
        selector.tick();
        check(running(selector, stockMelee) && !running(selector, tactical), "stock movement regains MOVE after the action");
    }

    private static void movementDemand() {
        check(!HundredInstinctGoal.needsWildMovement(IDLE_PACK, false, false, false, false, 0), "solo idle is not a movement action");
        check(!HundredInstinctGoal.needsWildMovement(HERBIVORE_ALERT, false, true, false, false, 11),
                "an alert bystander observation does not reserve MOVE");
        check(HundredInstinctGoal.needsWildMovement(IDLE_PACK, true, false, false, false, 0),
                "distant pack regroup is a real movement action");
        check(HundredInstinctGoal.needsWildMovement(HERD_STAMPEDE, false, true, false, false, 4),
                "an actually frightened herbivore still gets a movement opportunity");
        check(!HundredInstinctGoal.needsWildMovement(CORNERED_BERSERK, false, true, false, false, 8),
                "a defensive combat stance without a lawful target cannot request a charge");
    }

    private static void observer() {
        GoalSelector selector = new GoalSelector(() -> InactiveProfiler.INSTANCE);
        var enabled = new AtomicBoolean(true);
        var observations = new AtomicInteger();
        var cleanups = new AtomicInteger();
        var nativeMove = new MovementProbe(() -> true);
        Goal senses = HundredInstinctMount.wildSensingGoal(enabled::get, observations::incrementAndGet, cleanups::incrementAndGet);
        selector.addGoal(0, nativeMove);
        selector.addGoal(0, senses);
        selector.tick();
        selector.tickRunningGoals(false); // vanilla's alternating execution of every-tick goals
        check(running(selector, nativeMove) && running(selector, senses), "observation does not steal movement from native AI");
        check(observations.get() == 2 && senses.getFlags().isEmpty(), "observer ticks on both passes and carries no flags");
        enabled.set(false);
        selector.tickRunningGoals(false);
        selector.tick();
        check(observations.get() == 2 && cleanups.get() >= 1 && !running(selector, senses),
                "next tick observes dynamic exemption, stops sampling, and releases its state");
        check(running(selector, nativeMove), "observer cleanup does not interrupt native movement");
        enabled.set(true);
        selector.tick();
        check(observations.get() == 3 && running(selector, senses), "a re-enabled animal can observe again");
    }

    private static final class SurvivalProbe extends PanicGoal {
        private final BooleanSupplier desired;

        SurvivalProbe(BooleanSupplier desired) {
            super(null, 1);
            this.desired = desired;
        }
        @Override public boolean canUse() { return desired.getAsBoolean(); }
        @Override public boolean canContinueToUse() { return canUse(); }
        @Override public void start() {}
        @Override public void stop() {}
        @Override public void tick() {}
    }

    private static final class MovementProbe extends Goal {
        private final BooleanSupplier desired;
        int ticks;

        MovementProbe(BooleanSupplier desired) {
            this.desired = desired;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        }
        @Override public boolean canUse() { return desired.getAsBoolean(); }
        @Override public boolean canContinueToUse() { return canUse(); }
        @Override public boolean requiresUpdateEveryTick() { return true; }
        @Override public void tick() { ticks++; }
    }

    private static boolean running(GoalSelector selector, Goal goal) {
        return selector.getAvailableGoals().stream().anyMatch(w -> w.getGoal() == goal && w.isRunning());
    }

    private static void exercise(String test, List<String> failures, Runnable action) {
        try { action.run(); }
        catch (AssertionError failure) { failures.add(test + ": " + failure.getMessage()); }
    }

    private static void check(boolean actual, String message) {
        if (!actual) throw new AssertionError(message);
    }
}
