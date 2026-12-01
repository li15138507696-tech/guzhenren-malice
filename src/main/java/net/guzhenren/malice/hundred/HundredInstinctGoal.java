package net.guzhenren.malice.hundred;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.guzhenren.malice.MaliceTags;
import net.guzhenren.malice.hundred.BeastInstinctRules.AlphaCandidate;
import net.guzhenren.malice.hundred.BeastInstinctRules.Memory;
import net.guzhenren.malice.hundred.BeastInstinctRules.Point;
import net.guzhenren.malice.hundred.BeastInstinctRules.RaidPressure;
import net.guzhenren.malice.hundred.BeastInstinctRules.Side;
import net.guzhenren.malice.hundred.BeastInstinctRules.State;
import net.guzhenren.malice.hundred.BeastTypes.Instinct;
import net.guzhenren.malice.hundred.BeastTypes.Medium;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FleeSunGoal;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.WrappedGoal;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.CrossbowAttackMob;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.monster.SpellcasterIllager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Server-side adaptation of the pure policy; takes no ownership of native skill timers or controls. */
public final class HundredInstinctGoal extends Goal {
    private static final double SENSE_RADIUS = 20;
    private static final double RETREAT_TARGET_LIMIT = 40, RETREAT_ANCHOR_LIMIT = 96;
    // Leave a block-centre quantization margin, then validate the actual native path.
    private static final double PLAN_TARGET_LIMIT = 39.15, PLAN_ANCHOR_LIMIT = 95;
    private static final int HURT_MEMORY = 100, JUVENILE_ALARM = 60;
    private static final long NEVER = Long.MIN_VALUE / 2;
    private static final ResourceLocation SPEED_ID = ResourceLocation.fromNamespaceAndPath("guzhenren_malice", "instinct_speed");
    private static final int[] HEIGHT_PROBES = {0, 1, -1, 2, -2};
    private static final int[][] WATER_COLUMNS = {
            {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {-1, 1}, {1, -1}, {-1, -1},
            {2, 0}, {-2, 0}, {0, 2}, {0, -2}
    };

    private final PathfinderMob mob;
    private final boolean raid;
    private final Side side;
    private final Goal wildSenses;
    private final List<WrappedGoal> nativeSunGoals;
    private HundredInstinctEcology.Profile profile;
    private Memory memory = Memory.initial();
    private Set<String> traits = Set.of();
    private LivingEntity sensed, authorizedTarget, ownedTarget, movementTarget, alarmTarget;
    private final WildTargetLease<LivingEntity> wildTarget;
    private PathfinderMob alpha, leaderPeer, colonyCore, raidRefuge;
    private boolean urgentPath, flankSpent, retreatBlocked, retreatingJuvenile, quickRetryUsed;
    private Point flank;
    private State movementState;
    private Action wildAction;
    private long lastWildObservation = NEVER;
    private Path ownedPath;
    private BlockPos ownedPathTarget;
    private Vec3 checkedRetreatThreat, checkedRetreatAnchor;
    private Travel ownedTravel;
    private Kite kite;
    private long kiteSince = NEVER, withdrawUntil = NEVER;
    private long lastSample = NEVER, lastPath = NEVER, lastAttack = NEVER, flankSince = NEVER;
    private long lastJuvenileStamp = Long.MIN_VALUE, alarmUntil = NEVER;
    private double speedModifier;

    public HundredInstinctGoal(PathfinderMob mob) {
        this.mob = mob;
        this.raid = HundredSafety.marked(mob);
        this.wildTarget = raid ? null : new WildTargetLease<>();
        this.side = (mob.getUUID().getLeastSignificantBits() & 1L) == 0 ? Side.LEFT : Side.RIGHT;
        // No JUMP flag: the land case also hands movement back to FloatGoal in fluid.
        setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK));
        wildSenses = raid ? null : HundredInstinctMount.wildSensingGoal(this::mounted,
                this::observeWild, this::stopWildSenses);
        nativeSunGoals = raid ? List.of() : mob.goalSelector.getAvailableGoals().stream()
                .filter(wrapped -> wrapped.getGoal() instanceof FleeSunGoal).toList();
    }

    public boolean isRaid() { return raid; }

    Goal wildSenses() { return wildSenses; }

    private HundredInstinctEcology.Profile profile() {
        if (profile == null) profile = HundredInstinctEcology.profile(mob);
        return profile;
    }

    private boolean mounted() {
        return HundredInstinctMount.active(mob);
    }

    private boolean floats() {
        return profile().medium() == Medium.GROUND && (mob.isInWater() || mob.isInLava());
    }

    /**
     * Gear-driven vanilla attack goals own bow/crossbow/swell/laser execution. Give them back
     * MOVE/LOOK in combat range so the tactical approach does not turn a skeleton into melee.
     */
    private boolean nativeCombatWindow() {
        if (raid || juvenile() || profile().id().startsWith("guzhenren:")) return false;
        double range = mob instanceof Creeper ? 5
                : mob instanceof RangedAttackMob || mob instanceof CrossbowAttackMob
                    || mob instanceof Guardian || mob instanceof SpellcasterIllager ? 16 : 0;
        if (range == 0) return false;
        LivingEntity target = mob.getTarget();
        return valid(target) && mob.distanceToSqr(target) <= range * range && mob.getSensing().hasLineOfSight(target);
    }

    private boolean nativeSunShelter() {
        if (nativeSunGoals.isEmpty()) return false;
        // FleeSunGoal itself requires a null combat target. Never assign one just
        // because our local sample sees a player while this exposed animal burns.
        return nativeSunGoals.stream().anyMatch(WrappedGoal::isRunning)
                || (mob.isOnFire() && mob.level().isDay() && mob.level().canSeeSky(mob.blockPosition())
                    && mob.getItemBySlot(EquipmentSlot.HEAD).isEmpty());
    }

    private boolean handsMovementToNative() {
        return floats() || nativeCombatWindow() || (!raid && (nativeSunShelter()
                || profile().medium() == Medium.WATER && !mob.isInWater()));
    }

    @Override public boolean canUse() {
        return mounted() && !handsMovementToNative() && (raid || needsWildMovement(wildAction));
    }
    @Override public boolean canContinueToUse() { return canUse(); }
    @Override public boolean requiresUpdateEveryTick() { return true; }

    @Override public void start() { urgentPath = true; }

    private boolean juvenile() { return mob.isBaby(); }

    private boolean passiveInstinct() {
        return profile().instinct() == Instinct.HERBIVORE || profile().instinct() == Instinct.COLONY_CORE;
    }

    /** Used by the mount's target event to reject autonomous pounces, not to invent targets. */
    public boolean allowsTargetChange(LivingEntity target) {
        if (target == null) return true;
        if (juvenile() || memory.state() == State.PANIC_FLEE || memory.state() == State.HERD_STAMPEDE) return false;
        if (raid) return HundredController.instinctRaidTarget(mob, target);
        if (!valid(target) || (passiveInstinct() && target != authorizedTarget)) return false;
        return profile().instinct() != Instinct.HERBIVORE || target == recentAttacker() || isAlarmSource(target);
    }

    private boolean isAlarmSource(LivingEntity target) {
        return target != null && target == alarmTarget && mob.tickCount < alarmUntil;
    }

    /** The mount/sampler supplies a fresh, local, same-family juvenile damage observation. */
    public void onJuvenileHurt(LivingEntity threat) {
        if (!mounted() || mob.isBaby() || !valid(threat)) return;
        alarmTarget = threat;
        alarmUntil = (long) mob.tickCount + JUVENILE_ALARM;
    }

    private record Action(State state, LivingEntity threat, LivingEntity combatTarget, double distance,
                          boolean forcedRaid, boolean juvenile, boolean danger) {}

    @Override public void tick() {
        if (!mounted() || handsMovementToNative()) { stop(); return; }
        if (!(mob.level() instanceof ServerLevel level)) return;
        long now = mob.tickCount;
        if (raid) {
            RaidPressure pressure = HundredController.instinctRaidPressure(mob);
            if (pressure == null) { stop(); return; }
            apply(level, plan(level, pressure, now), now);
        } else {
            observeWild(); // observer normally runs first, but never decide twice on one tick
            if (needsWildMovement(wildAction)) apply(level, wildAction, now);
            else stop();
        }
    }

    private void observeWild() {
        if (!(mob.level() instanceof ServerLevel level) || lastWildObservation == mob.tickCount) return;
        lastWildObservation = mob.tickCount;
        wildAction = plan(level, null, lastWildObservation);
        if (nativeSunShelter()) {
            releasePublishedWildTarget();
        } else if (wildAction.combatTarget == null) {
            authorizedTarget = null;
            if (wildAction.juvenile || passiveInstinct()) updateTarget(null);
            else releasePublishedWildTarget();
        }
    }

    private Action plan(ServerLevel level, RaidPressure pressure, long now) {
        // Only this boundary may query nearby entities or the bounded raid roster.
        if ((now + mob.getId()) % 20 == 0 && lastSample != now) {
            lastSample = now;
            sample(level);
        }

        LivingEntity hurtBy = recentAttacker();
        if (now >= alarmUntil || !valid(alarmTarget)) alarmTarget = null;
        LivingEntity threat = chooseThreat(hurtBy);
        double distance = threat == null ? 0 : Math.sqrt(mob.distanceToSqr(threat));
        boolean forcedRaid = pressure != null && (distance >= RETREAT_TARGET_LIMIT
                || pressure.anchorDistance() >= RETREAT_ANCHOR_LIMIT || pressure.waveAlive() <= 2);
        if (raid && ownedTravel == Travel.RETREAT && (forcedRaid || retreatPathOutOfBounds(threat))) {
            stopPath();
            urgentPath = true;
        }
        if (juvenile()) {
            boolean danger = !forcedRaid && (hurtBy != null || (threat != null && distance <= 6));
            return new Action(State.IDLE_PACK, threat, null, distance, forcedRaid, true, danger);
        }

        boolean cornered = retreatBlocked && threat == movementTarget && distance <= 7;
        boolean boss = mob.getType().is(MaliceTags.BOSS);
        int realm = realm(mob, profile());
        boolean watchOnly = neutralPlayerEncounter(threat, hurtBy);
        boolean wildHerbivore = !raid && profile().instinct() == Instinct.HERBIVORE;
        boolean provokedByThreat = threat != null && threat == hurtBy;
        boolean alarmFromThreat = isAlarmSource(threat);
        var observation = new BeastInstinctRules.Observation(watchOnly ? Instinct.HERBIVORE : profile().instinct(),
                profile().medium(), realm, boss, health(mob), threat != null, distance,
                wildHerbivore ? provokedByThreat : hurtBy != null,
                wildHerbivore ? alarmFromThreat : alarmTarget != null, cornered, samePack(leaderPeer), traits, pressure);
        State before = memory.state();
        int previousTicks = memory.ticksInState();
        var decision = BeastInstinctRules.decide(observation, memory);
        memory = decision.memory();
        // A low-tier wild herbivore cannot gain a pounce from a conflicting datapack BOSS tag.
        // A locally confirmed attack on juvenile kin remains the explicit retaliation override.
        boolean passiveLowHerbivore = wildHerbivore && realm < 3 && !alarmFromThreat;
        if ((passiveLowHerbivore || watchOnly) && decision.keepCombatTarget()) {
            int age = before == State.HERBIVORE_ALERT ? Math.min(Integer.MAX_VALUE - 1, previousTicks) + 1 : 0;
            memory = new Memory(State.HERBIVORE_ALERT, age, memory.morale());
        }
        State state = memory.state();
        // A wild herbivore's aggressive stance is never permission to target a different entity.
        LivingEntity combatTarget = BeastInstinctRules.keepCombatTarget(state)
                && (!wildHerbivore || provokedByThreat || alarmFromThreat) ? threat : null;
        return new Action(state, threat, combatTarget, distance, forcedRaid, false, false);
    }

    private boolean needsWildMovement(Action action) {
        if (action == null) return false;
        if (action.juvenile) return action.danger
                || samePack(alpha) && mob.distanceToSqr(alpha) > 9;
        boolean regroup = samePack(alpha) && mob.distanceToSqr(alpha) > 16;
        if (samePack(colonyCore)) {
            Point actor = point(mob);
            Point guard = groupPoint(actor, action.threat == null ? null : point(action.threat));
            regroup = guard != null && distanceSq(actor, guard) > 4;
        }
        boolean avoidColonyThreat = action.threat != null && action.distance <= 12
                && profile().instinct() == Instinct.COLONY_CORE;
        return needsWildMovement(action.state, regroup, action.threat != null, avoidColonyThreat,
                action.combatTarget != null, action.distance);
    }

    static boolean needsWildMovement(State state, boolean regroup, boolean threat, boolean avoidColonyThreat,
                                     boolean combatTarget, double distance) {
        return switch (state) {
            case IDLE_PACK, PACK_RALLY -> regroup;
            case HERBIVORE_ALERT -> regroup || avoidColonyThreat;
            case STALK_WARN -> threat && distance > 6;
            case HERD_STAMPEDE, PANIC_FLEE, TACTICAL_RETREAT -> threat;
            case FLANK_ENGAGE, SKIRMISH_KITE, CORNERED_BERSERK -> combatTarget;
        };
    }

    private void apply(ServerLevel level, Action action, long now) {
        LivingEntity threat = action.threat, combatTarget = action.combatTarget;
        if (action.juvenile) {
            updateTarget(null);
            moveJuvenile(level, threat, action.danger, now);
            return;
        }
        State state = action.state;
        double distance = action.distance;
        boolean forcedRaid = action.forcedRaid;
        updateTarget(combatTarget);

        if (threat != movementTarget || state != movementState) {
            stopPath();
            movementTarget = threat;
            movementState = state;
            urgentPath = true;
            retreatBlocked = false;
            flank = null;
            flankSpent = false;
            kiteSince = now;
            withdrawUntil = NEVER;
        }
        updateKite(state, distance, now);
        if (threat != null && state != State.IDLE_PACK) mob.getLookControl().setLookAt(threat, 30, 30);
        speed(switch (state) {
            case HERD_STAMPEDE, PANIC_FLEE -> .18;
            case CORNERED_BERSERK -> .12;
            case TACTICAL_RETREAT, SKIRMISH_KITE -> .08;
            case STALK_WARN -> -.12;
            default -> 0;
        });

        if (dueToPath(now)) {
            Waypoint path = destination(state, threat, distance, forcedRaid, now);
            if (path.point != null) submitPath(level, path, threat, now);
            else if (path.kind == Travel.RETREAT && threat != null) {
                retreatBlocked = true;
                nextPath(now);
                stopPath();
            } else stopPath();
        }
        if ((state == State.FLANK_ENGAGE || state == State.CORNERED_BERSERK || kite == Kite.PRESS)
                && mob.getTarget() == combatTarget && valid(combatTarget) && now - lastAttack >= 20
                && mob.isWithinMeleeAttackRange(combatTarget) && mob.getSensing().hasLineOfSight(combatTarget)
                && !nativeCombatWindow()) {
            lastAttack = now;
            mob.doHurtTarget(combatTarget);
            if (kite == Kite.PRESS) withdrawUntil = now + 24;
        }
    }

    private enum Kite { ORBIT, PRESS, WITHDRAW }

    private void updateKite(State state, double distance, long now) {
        Kite planned = null;
        if (state == State.SKIRMISH_KITE) {
            long phase = (now - kiteSince) % 80;
            planned = now < withdrawUntil || phase >= 58 ? Kite.WITHDRAW
                    : phase >= 28 ? Kite.PRESS : distance < 5 ? Kite.WITHDRAW : Kite.ORBIT;
        }
        if (kite != planned) {
            if (planned != null) {
                stopPath();
                urgentPath = true;
            }
            kite = planned;
        }
    }

    /** A neutral vanilla animal can keep its native prey/anger target, not invent player aggression. */
    private boolean neutralPlayerEncounter(LivingEntity threat, LivingEntity hurtBy) {
        if (raid || !(threat instanceof ServerPlayer) || hurtBy != null || alarmTarget != null
                || valid(ownedTarget) || valid(mob.getTarget())) return false;
        EntityType<?> type = mob.getType();
        return type == EntityType.FOX || type == EntityType.OCELOT || type == EntityType.POLAR_BEAR || type == EntityType.WOLF;
    }

    private LivingEntity recentAttacker() {
        LivingEntity attacker = mob.getLastHurtByMob();
        long age = (long) mob.tickCount - mob.getLastHurtByMobTimestamp();
        return age >= 0 && age <= HURT_MEMORY && valid(attacker) ? attacker : null;
    }

    private LivingEntity chooseThreat(LivingEntity hurtBy) {
        if (alarmTarget != null) return alarmTarget;
        if (hurtBy != null) return hurtBy;
        if (!raid && !juvenile() && profile().instinct() == Instinct.PREDATOR && samePack(alpha)) {
            LivingEntity leaderTarget = alpha.getTarget();
            if (valid(leaderTarget)) return leaderTarget;
        }
        if (!juvenile() && (raid || !passiveInstinct())) {
            if (valid(ownedTarget)) return ownedTarget;
            if (valid(mob.getTarget())) return mob.getTarget();
        }
        return valid(sensed) ? sensed : null;
    }

    private boolean valid(LivingEntity target) {
        if (target == null || target == mob || !target.isAlive() || target.isRemoved() || target.level() != mob.level()) return false;
        if (raid) return HundredController.instinctRaidTarget(mob, target);
        // Retain legitimate native/defensive targets, but do not attack spectators or creative players.
        return mob.distanceToSqr(target) <= 32 * 32 && !mob.isAlliedTo(target)
                && (!(target instanceof ServerPlayer player) || HundredController.eligible(player))
                && (!(target instanceof PathfinderMob peer) || !matchingScope(peer)
                    || !HundredInstinctEcology.sameFamily(profile(), HundredInstinctEcology.profile(peer)));
    }

    private void updateTarget(LivingEntity wanted) {
        authorizedTarget = wanted;
        LivingEntity current = mob.getTarget();
        if (wanted != null) {
            if (current != wanted) {
                if (raid) mob.setTarget(wanted);
                else wildTarget.publish(wanted,mob::getTarget,mob::setTarget);
            }
            // May retain a native seed, but only an actually published wild target
            // may be removed during a handoff to native survival.
            ownedTarget = mob.getTarget() == wanted ? wanted : null;
        } else {
            if (!raid && wildTarget.owned()==current && current!=null) releasePublishedWildTarget();
            else if (current != null) mob.setTarget(null);
            ownedTarget = null;
        }
    }

    private void releasePublishedWildTarget() {
        if (wildTarget==null || wildTarget.owned()==null) return;
        var prior=wildTarget.owned();
        wildTarget.release(mob::getTarget,mob::setTarget);
        if (ownedTarget==prior) ownedTarget=null;
    }

    void targetWriteOpened(Object event,LivingEntity original) {
        if (wildTarget!=null) wildTarget.opened(event,original);
    }

    void targetWriteAccepted(Object event,LivingEntity target) {
        if (wildTarget!=null && wildTarget.accepted(event,target)) ownedTarget=null;
    }

    private void sample(ServerLevel level) {
        profile = HundredInstinctEcology.profile(mob);
        traits = HundredInstinctEcology.traits(mob);
        AABB area = AABB.ofSize(mob.position(), SENSE_RADIUS * 2, SENSE_RADIUS * 2, SENSE_RADIUS * 2);
        LivingEntity nearest = null, alarm = null;
        PathfinderMob nearestCore = null, nearestRefuge = null;
        double nearestSq = Double.POSITIVE_INFINITY, coreSq = Double.POSITIVE_INFINITY,
                refugeSq = Double.POSITIVE_INFINITY;
        long stamp = lastJuvenileStamp;
        ArrayList<AlphaCandidate> candidates = new ArrayList<>();
        ArrayList<PathfinderMob> adults = new ArrayList<>();
        if (!mob.isBaby()) {
            adults.add(mob);
            candidates.add(candidate(mob, profile));
        }

        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (entity == mob || entity.isRemoved() || !area.contains(entity.position())) continue;
            double distanceSq = mob.distanceToSqr(entity);
            if (distanceSq > SENSE_RADIUS * SENSE_RADIUS) continue;
            if (entity instanceof ServerPlayer && distanceSq < nearestSq && valid(entity)
                    && (raid || mob.getSensing().hasLineOfSight(entity))) {
                nearest = entity;
                nearestSq = distanceSq;
            }
            if (!(entity instanceof PathfinderMob peer) || !matchingScope(peer)) continue;
            boolean activeAdult = !peer.isBaby() && peer.isAlive() && HundredInstinctMount.active(peer);
            if (raid && activeAdult && HundredSafety.realmOf(peer) == 1
                    && (nearestRefuge == null || distanceSq < refugeSq
                        || distanceSq == refugeSq && peer.getId() < nearestRefuge.getId())) {
                // Siege refuge can be a different species, but must be an active allied hundred king.
                nearestRefuge = peer;
                refugeSq = distanceSq;
            }
            var other = HundredInstinctEcology.profile(peer);
            if (!HundredInstinctEcology.sameFamily(profile, other)) continue;
            if (peer.isBaby()) {
                // Do not require isAlive here: a recent lethal hit may still be observable.
                long evidence = HundredInstinctMount.juvenileHurtStamp(peer);
                if (evidence > stamp) {
                    LivingEntity attacker = HundredInstinctMount.juvenileAttacker(peer);
                    if (valid(attacker)) { stamp = evidence; alarm = attacker; }
                }
            } else if (activeAdult) {
                adults.add(peer);
                candidates.add(candidate(peer, other));
                if (other.instinct() == Instinct.COLONY_CORE && distanceSq < coreSq) {
                    nearestCore = peer;
                    coreSq = distanceSq;
                }
            }
        }

        if (stamp > lastJuvenileStamp) {
            lastJuvenileStamp = stamp;
            onJuvenileHurt(alarm);
        }
        alpha = null;
        var leader = BeastInstinctRules.chooseAlpha(candidates);
        if (leader.isPresent()) for (PathfinderMob adult : adults) {
            if (leader.get().equals(adult.getUUID())) { alpha = adult; break; }
        }
        // Keep a peer reference even when this animal is the alpha, to revalidate support dynamically.
        leaderPeer = alpha == mob ? null : alpha;
        if (alpha == mob) {
            for (PathfinderMob adult : adults) if (adult != mob) { leaderPeer = adult; break; }
        }
        colonyCore = nearestCore;
        raidRefuge = nearestRefuge;
        if (raid && nearest == null && !valid(mob.getTarget()) && !valid(ownedTarget))
            nearest = HundredController.instinctRaidFallback(mob);
        sensed = nearest;
    }

    private static AlphaCandidate candidate(PathfinderMob beast, HundredInstinctEcology.Profile species) {
        double health = health(beast);
        // All observers submit the same inputs for a candidate, including themselves.
        return new AlphaCandidate(beast.getUUID(), realm(beast, species), true, health, .18 + .70 * health);
    }

    private boolean matchingScope(PathfinderMob peer) {
        if (raid != HundredSafety.marked(peer)) return false;
        return !raid || mob.getPersistentData().getUUID(HundredSafety.RAID)
                .equals(peer.getPersistentData().getUUID(HundredSafety.RAID));
    }

    private boolean samePack(PathfinderMob peer) {
        return peer != null && peer != mob && peer.isAlive() && !peer.isRemoved() && peer.level() == mob.level()
                && !peer.isBaby() && matchingScope(peer) && mob.distanceToSqr(peer) <= SENSE_RADIUS * SENSE_RADIUS
                && HundredInstinctMount.active(peer);
    }

    private static int realm(PathfinderMob beast, HundredInstinctEcology.Profile species) {
        int marked = HundredSafety.realmOf(beast);
        return marked >= 0 ? marked : species.id().startsWith("guzhenren:") ? HundredRealms.rank(species.id()) : -1;
    }

    private static double health(PathfinderMob beast) {
        return Math.max(0, Math.min(1, beast.getHealth() / Math.max(1.0, beast.getMaxHealth())));
    }

    private void moveJuvenile(ServerLevel level, LivingEntity threat, boolean danger, long now) {
        if (threat != movementTarget || danger != retreatingJuvenile) {
            stopPath();
            movementTarget = threat;
            retreatingJuvenile = danger;
            urgentPath = true;
        }
        speed(danger ? .12 : 0);
        if (!dueToPath(now)) return;
        Waypoint path = danger && threat != null ? retreat(point(mob), point(threat), 9)
                : new Waypoint(samePack(alpha) && mob.distanceToSqr(alpha) > 9 ? point(alpha) : null, Travel.ADVANCE);
        if (path.point == null) stopPath();
        else submitPath(level, path, threat, now);
    }

    private enum Travel { ADVANCE, FLANK, RETREAT }
    private record Waypoint(Point point, Travel kind) { }

    private Waypoint destination(State state, LivingEntity threat, double distance, boolean forcedRaid, long now) {
        Point actor = point(mob);
        Point victim = threat == null ? null : point(threat);
        Medium medium = profile().medium();
        Point destination;
        switch (state) {
            case IDLE_PACK -> destination = groupPoint(actor, null);
            case HERBIVORE_ALERT -> {
                if (profile().instinct() == Instinct.COLONY_CORE && victim != null && distance <= 12) {
                    return retreat(actor, victim, 7);
                }
                destination = groupPoint(actor, victim);
            }
            case PANIC_FLEE, HERD_STAMPEDE -> {
                return victim == null ? new Waypoint(null, Travel.ADVANCE) : retreat(actor, victim, 11);
            }
            case TACTICAL_RETREAT -> {
                return victim == null ? new Waypoint(null, Travel.ADVANCE) : tacticalRetreat(actor, victim);
            }
            case STALK_WARN -> destination = victim != null && distance > 6
                    ? BeastInstinctRules.flankPoint(medium, actor, victim, side) : null;
            case PACK_RALLY -> destination = groupPoint(actor, victim);
            case SKIRMISH_KITE -> {
                if (victim != null && kite == Kite.WITHDRAW) return retreat(actor, victim, 6);
                destination = victim == null || kite == Kite.PRESS ? direct(victim)
                        : BeastInstinctRules.flankPoint(medium, actor, victim, side);
            }
            case FLANK_ENGAGE -> {
                // One bounded detour, then close the gap: never orbit forever instead of attacking.
                if (victim != null && distance > 6 && distance <= SENSE_RADIUS && !flankSpent && !forcedRaid) {
                    if (flank == null) {
                        flank = BeastInstinctRules.flankPoint(medium, actor, victim, side);
                        flankSince = now;
                    }
                    if (distanceSq(actor, flank) > 5 && now - flankSince < 50)
                        return new Waypoint(flank, Travel.FLANK);
                    flankSpent = true;
                }
                destination = direct(victim);
            }
            case CORNERED_BERSERK -> destination = direct(victim);
            default -> throw new IllegalStateException("unhandled instinct state " + state);
        }
        return new Waypoint(destination, Travel.ADVANCE);
    }

    private Point groupPoint(Point actor, Point victim) {
        if (!raid && samePack(colonyCore)) {
            return BeastInstinctRules.guardPoint(profile().medium(), point(colonyCore),
                    victim == null ? actor : victim, side);
        }
        if (samePack(alpha) && mob.distanceToSqr(alpha) > 16) return point(alpha);
        return null;
    }

    private Point direct(Point victim) {
        return victim != null && profile().medium() == Medium.FLIGHT
                ? new Point(victim.x(), victim.y() + 1.5, victim.z()) : victim;
    }

    private Waypoint tacticalRetreat(Point actor, Point victim) {
        if (raid && HundredSafety.realmOf(mob) == 0 && samePack(raidRefuge)
                && HundredSafety.realmOf(raidRefuge) == 1) {
            Point king = point(raidRefuge);
            Point towards = refugeStep(profile().medium(), actor, king);
            if (towards == null) return new Waypoint(null, Travel.ADVANCE); // already in the king's cover
            Point safe = clipRetreat(actor, towards, victim, HundredController.instinctRaidAnchor(mob));
            if (safe != null && distanceSq(safe, victim) > 4 * 4) return new Waypoint(safe, Travel.RETREAT);
        }
        return retreat(actor, victim, 11);
    }

    private static Point refugeStep(Medium medium, Point actor, Point king) {
        double dx = king.x() - actor.x(), dz = king.z() - actor.z();
        double rawHeight = king.y() - actor.y();
        double dy = switch (medium) {
            case GROUND -> 0;
            case FLIGHT -> Math.max(-4, Math.min(4, rawHeight));
            case WATER -> Math.max(-2, Math.min(2, rawHeight));
        };
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (distance <= 2.5) return null;
        double scale = Math.min(11, distance - 2) / distance;
        return new Point(actor.x() + dx * scale, actor.y() + dy * scale, actor.z() + dz * scale);
    }

    private Waypoint retreat(Point actor, Point victim, double step) {
        Point target = BeastInstinctRules.retreatPoint(profile().medium(), actor, victim, step).orElse(null);
        if (raid) target = clipRetreat(actor, target, victim, HundredController.instinctRaidAnchor(mob));
        return new Waypoint(target, Travel.RETREAT);
    }

    private static Point clipRetreat(Point actor, Point goal, Point victim, Vec3 anchor) {
        if (goal == null || anchor == null) return null;
        if (insidePlanningLeashes(goal, victim, anchor)) return goal;
        if (!insidePlanningLeashes(actor, victim, anchor)) return null;
        // Both leashes are convex; shorten the same movement ray without inventing a teleport.
        double low = 0, high = 1;
        Point best = actor;
        for (int i = 0; i < 20; i++) {
            double mid = (low + high) / 2;
            Point sample = new Point(actor.x() + (goal.x() - actor.x()) * mid,
                    actor.y() + (goal.y() - actor.y()) * mid,
                    actor.z() + (goal.z() - actor.z()) * mid);
            if (insidePlanningLeashes(sample, victim, anchor)) { low = mid; best = sample; }
            else high = mid;
        }
        return distanceSq(actor, best) < .01 ? null : best;
    }

    private static boolean insidePlanningLeashes(Point point, Point victim, Vec3 anchor) {
        return distanceSq(point, victim) < PLAN_TARGET_LIMIT * PLAN_TARGET_LIMIT
                && anchor.distanceToSqr(point.x(), point.y(), point.z()) < PLAN_ANCHOR_LIMIT * PLAN_ANCHOR_LIMIT;
    }

    private boolean dueToPath(long now) {
        long age = now - lastPath;
        return age >= 25 + Math.floorMod(mob.getId(), 16) || (urgentPath && age >= 10);
    }

    private void nextPath(long now) {
        lastPath = now;
        urgentPath = false;
    }

    private void submitPath(ServerLevel level, Waypoint waypoint, LivingEntity threat, long now) {
        nextPath(now);
        Medium medium = profile().medium();
        Point destination = waypoint.kind == Travel.RETREAT
                ? withinNavigationRange(point(mob), waypoint.point, mob.getAttributeValue(Attributes.FOLLOW_RANGE))
                : waypoint.point;
        Point safe = safePoint(level, destination, medium);
        boolean leashed = waypoint.kind == Travel.RETREAT && raid;
        Vec3 leash = leashed ? HundredController.instinctRaidAnchor(mob) : null;
        Vec3 victim = leashed && threat != null ? threat.position() : null;
        var navigation = mob.getNavigation();
        Path previous = navigation.getPath();
        if (ownedPath != null && samePathTarget(previous, navigation.getTargetPos())) ownedPath = previous;
        Path proposal=pathProposal(level,safe,medium,waypoint.kind==Travel.RETREAT,leashed,victim,leash);
        boolean moved = proposal != null && navigation.moveTo(proposal, 1);
        if (moved) {
            quickRetryUsed=false;
            ownedPath = navigation.getPath();
            ownedPathTarget = navigation.getTargetPos();
            ownedTravel = waypoint.kind;
            checkedRetreatThreat = victim;
            checkedRetreatAnchor = leash;
        } else {
            stopPath();
            // A brief airborne/initialization window can reject an otherwise valid native path.
            // Retry once after the existing ten-tick urgent delay, then use normal staggered backoff.
            if(!quickRetryUsed){urgentPath=true;quickRetryUsed=true;}
        }
        if (waypoint.kind == Travel.RETREAT) retreatBlocked = !moved;
        if (waypoint.kind == Travel.FLANK && !moved) flankSpent = true;
    }

    /** Short-range native creatures take a reachable first retreat step, then reevaluate. */
    private static Point withinNavigationRange(Point from, Point to, double nativeRange) {
        double x=to.x()-from.x(),y=to.y()-from.y(),z=to.z()-from.z();
        double distance=Math.abs(x)+Math.abs(y)+Math.abs(z);
        // Leave room for the navigator's block rounding, especially on diagonal routes.
        double budget=Math.max(0.5,nativeRange-1.5);
        if(distance<=budget)return to;
        double scale=budget/distance;
        return new Point(from.x()+x*scale,from.y()+y*scale,from.z()+z*scale);
    }

    private Path pathProposal(ServerLevel level,Point point,Medium medium,boolean retreat,boolean leashed,
                              Vec3 victim,Vec3 anchor){
        if(point==null||leashed&&!insideRetreatLeashes(point.x(),point.y(),point.z(),victim,anchor))return null;
        Path path=mob.getNavigation().createPath(BlockPos.containing(point.x(),point.y(),point.z()),0);
        if(path==null)return null;
        var end=path.getEndNode();
        if(end==null||retreat&&!path.canReach()||!routeEndpoint(level,path.getTarget(),medium)
                ||!routeEndpoint(level,new BlockPos(end.x,end.y,end.z),medium)
                ||leashed&&!retreatPathWithinLeashes(path,victim,anchor))return null;
        return path;
    }

    private static boolean routeEndpoint(ServerLevel level, BlockPos endpoint, Medium medium) {
        return level.hasChunkAt(endpoint) && (medium != Medium.WATER || level.getBlockState(endpoint).is(Blocks.WATER));
    }

    private boolean retreatPathOutOfBounds(LivingEntity threat) {
        Path path = mob.getNavigation().getPath();
        if (path == null || path.isDone()) return false;
        Vec3 victim = threat == null ? null : threat.position();
        Vec3 anchor = HundredController.instinctRaidAnchor(mob);
        if (path == ownedPath && java.util.Objects.equals(victim, checkedRetreatThreat)
                && java.util.Objects.equals(anchor, checkedRetreatAnchor)) return false;
        if (!retreatPathWithinLeashes(path, victim, anchor)) return true;
        if (path == ownedPath || samePathTarget(path, mob.getNavigation().getTargetPos())) {
            ownedPath = path;
            checkedRetreatThreat = victim;
            checkedRetreatAnchor = anchor;
        }
        return false;
    }

    private static boolean retreatPathWithinLeashes(Path path, Vec3 victim, Vec3 anchor) {
        BlockPos target = path.getTarget();
        if (!insideRetreatLeashes(target.getX() + .5, target.getY(), target.getZ() + .5, victim, anchor)) return false;
        for (int i = path.getNextNodeIndex(); i < path.getNodeCount(); i++) {
            var node = path.getNode(i);
            if (!insideRetreatLeashes(node.x + .5, node.y, node.z + .5, victim, anchor)) return false;
        }
        return true;
    }

    private static boolean insideRetreatLeashes(double x, double y, double z, Vec3 victim, Vec3 anchor) {
        return victim != null && anchor != null
                && victim.distanceToSqr(x, y, z) < RETREAT_TARGET_LIMIT * RETREAT_TARGET_LIMIT
                && anchor.distanceToSqr(x, y, z) < RETREAT_ANCHOR_LIMIT * RETREAT_ANCHOR_LIMIT;
    }

    /** Probe only loaded destinations. Exact water blocks exclude waterlogged land paths. */
    private static Point safePoint(ServerLevel level, Point point, Medium medium) {
        BlockPos base = BlockPos.containing(point.x(), point.y(), point.z());
        if (medium == Medium.WATER) return waterPoint(level, base);
        if (!level.hasChunkAt(base)) return null;
        for (int dy : HEIGHT_PROBES) {
            BlockPos pos = base.offset(0, dy, 0);
            if (level.isOutsideBuildHeight(pos)) continue;
            boolean passable = switch (medium) {
                case WATER -> false; // already handled above
                case FLIGHT -> !level.isOutsideBuildHeight(pos.above()) && level.isEmptyBlock(pos) && level.isEmptyBlock(pos.above());
                case GROUND -> level.getFluidState(pos).isEmpty() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
            };
            if (passable) return new Point(point.x(), pos.getY() + (medium == Medium.GROUND ? 0 : .5), point.z());
        }
        return null;
    }

    private static Point waterPoint(ServerLevel level, BlockPos base) {
        for (int[] offset : WATER_COLUMNS) {
            BlockPos column = base.offset(offset[0], 0, offset[1]);
            if (!level.hasChunkAt(column)) continue;
            for (int dy : HEIGHT_PROBES) {
                BlockPos pos = column.offset(0, dy, 0);
                if (!level.isOutsideBuildHeight(pos) && level.getBlockState(pos).is(Blocks.WATER)) {
                    return new Point(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
                }
            }
        }
        return null;
    }

    private void stopPath() { stopPath(true); }

    private void stopPath(boolean acceptRecalculatedPath) {
        var navigation = mob.getNavigation();
        Path current = navigation.getPath();
        if (ownedPath != null && current != null && (current == ownedPath
                || acceptRecalculatedPath && samePathTarget(current, navigation.getTargetPos()))) navigation.stop();
        ownedPath = null;
        ownedPathTarget = null;
        ownedTravel = null;
        checkedRetreatThreat = checkedRetreatAnchor = null;
    }

    private boolean samePathTarget(Path current, BlockPos reportedTarget) {
        return current != null && ownedPathTarget != null
                && ownedPathTarget.equals(current.getTarget()) && ownedPathTarget.equals(reportedTarget);
    }

    private void speed(double value) {
        if (speedModifier == value) return;
        var movement = mob.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement != null) {
            if (value == 0) movement.removeModifier(SPEED_ID);
            else movement.addOrUpdateTransientModifier(
                    new AttributeModifier(SPEED_ID, value, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        speedModifier = value;
    }

    @Override public void stop() {
        // A new owner/order/disabled setting gets the native target back untouched.
        boolean ownsMovement = mounted() && !handsMovementToNative();
        stopPath(ownsMovement);
        speed(0);
        resetMovement();
        if (raid) {
            if (ownsMovement && ownedTarget != null && mob.getTarget() == ownedTarget) mob.setTarget(null);
            authorizedTarget = ownedTarget = null;
            memory = Memory.initial();
        } else if (mounted() && nativeSunShelter()) {
            releasePublishedWildTarget();
        }
    }

    private void resetMovement() {
        quickRetryUsed=false;
        movementTarget = null;
        movementState = null;
        flank = null;
        flankSpent = false;
        retreatBlocked = false;
        urgentPath = false;
        retreatingJuvenile = false;
        kite = null;
    }

    private void stopWildSenses() {
        // Exemption is a native handoff. Withdraw only our still-owned target.
        releasePublishedWildTarget();
        stopPath(false);
        speed(0);
        resetMovement();
        memory = Memory.initial();
        authorizedTarget = ownedTarget = null;
        wildAction = null;
        lastWildObservation = NEVER;
        sensed = null;
        alarmTarget = null;
        alarmUntil = NEVER;
        alpha = leaderPeer = colonyCore = null;
        traits = Set.of();
    }

    /** Idempotent unload/removal cleanup; target cleanup is scoped to this Goal's own target. */
    public void dispose() {
        stop();
        if (!raid) stopWildSenses();
        lastSample = lastPath = lastAttack = flankSince = kiteSince = withdrawUntil = alarmUntil = NEVER;
        lastJuvenileStamp = Long.MIN_VALUE;
        profile = null;
        sensed = null;
        alarmTarget = null;
        alpha = leaderPeer = colonyCore = raidRefuge = null;
        traits = Set.of();
    }

    private static Point point(LivingEntity entity) {
        return new Point(entity.getX(), entity.getY(), entity.getZ());
    }

    private static double distanceSq(Point a, Point b) {
        double x = a.x() - b.x(), y = a.y() - b.y(), z = a.z() - b.z();
        return x * x + y * y + z * z;
    }
}
