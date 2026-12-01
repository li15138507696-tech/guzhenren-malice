package net.guzhenren.malice.hundred;

import java.util.Collection;
import java.util.Comparator;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.guzhenren.malice.hundred.BeastTypes.Instinct;
import net.guzhenren.malice.hundred.BeastTypes.Medium;

/** Deterministic beast decisions and waypoint proposals. Owns no world, entity or saved state. */
public final class BeastInstinctRules {
    public enum State {
        IDLE_PACK, HERBIVORE_ALERT, HERD_STAMPEDE, STALK_WARN, PACK_RALLY, FLANK_ENGAGE,
        SKIRMISH_KITE, TACTICAL_RETREAT, CORNERED_BERSERK, PANIC_FLEE
    }

    public enum Side { LEFT, RIGHT }

    private static final Set<String> COWARD = Set.of(
            "danxiao_rushu", "weisuo_buqian", "chouchu_buqian", "weimi_buzhen");
    private static final Set<String> FIERCE = Set.of(
            "shouxing_dafa", "kuangye_zhixin", "nuqi_chongchong", "yexing_nangai");
    private static final Set<String> AGILE = Set.of("dongru_tuotu", "jianbu_rufei");

    private static final double HEAVY_INJURY = .30;
    private static final double RAID_TARGET_LIMIT = 40;
    private static final double RAID_ANCHOR_LIMIT = 96;
    private static final int RAID_FEW_BEASTS = 2;
    private static final double MAX_RETREAT_STEP = 12;
    private static final double MIN_MOVEMENT = 1e-6;

    private BeastInstinctRules() {}

    /** Null in the wild. Use live beasts in this wave (not remaining time) and distance in blocks. */
    public record RaidPressure(double anchorDistance, int waveAlive) {
        public RaidPressure {
            nonnegative(anchorDistance, "anchorDistance");
            if (waveAlive < 0) throw new IllegalArgumentException("negative waveAlive");
        }
    }

    /**
     * The caller validates threat/pack evidence. For a wild herbivore both provocation flags refer
     * to the selected threat: a recent attacker of this beast or of local juvenile kin. Proximity
     * alone is not provocation. targetDistance is measured in blocks and ignored when threatPresent
     * is false (normally pass 0 there). Realm is zero-based (-1 for unranked); boss is independent.
     * Callers own death and removal, not this policy.
     */
    public record Observation(Instinct instinct, Medium medium, int realm, boolean boss,
                              double healthFraction, boolean threatPresent, double targetDistance,
                              boolean underAttack, boolean offspringAttacked, boolean cornered,
                              boolean packSupport, Set<String> traitIds, RaidPressure raidPressure) {
        public Observation {
            Objects.requireNonNull(instinct, "instinct");
            Objects.requireNonNull(medium, "medium");
            checkRealm(realm);
            unitFraction(healthFraction, "healthFraction");
            nonnegative(targetDistance, "targetDistance");
            traitIds = Set.copyOf(traitIds);
        }
    }

    /** Age is elapsed game ticks in this state, zero on the tick the state is entered. */
    public record Memory(State state, int ticksInState, double morale) {
        public Memory {
            Objects.requireNonNull(state, "state");
            if (ticksInState < 0) throw new IllegalArgumentException("negative ticksInState");
            unitFraction(morale, "morale");
        }

        public static Memory initial() {
            return new Memory(State.IDLE_PACK, 0, .60);
        }
    }

    public record Decision(Memory memory) {
        public Decision {
            Objects.requireNonNull(memory, "memory");
        }

        public State state() {
            return memory.state;
        }

        public boolean keepCombatTarget() {
            return BeastInstinctRules.keepCombatTarget(state());
        }
    }

    /** A stance may permit keeping a still-valid target; this does not imply a target exists. */
    public static boolean keepCombatTarget(State state) {
        return switch (state) {
            case IDLE_PACK, HERBIVORE_ALERT, HERD_STAMPEDE, PANIC_FLEE -> false;
            case STALK_WARN, PACK_RALLY, FLANK_ENGAGE, SKIRMISH_KITE, TACTICAL_RETREAT, CORNERED_BERSERK -> true;
        };
    }

    /** Evaluate once per game tick, feeding back the returned memory on the next tick. */
    public static Decision decide(Observation o, Memory previous) {
        boolean resolute = o.boss || o.realm >= 3;
        boolean raid = o.raidPressure != null;
        boolean wildHerbivore = !raid && o.instinct == Instinct.HERBIVORE;
        boolean defending = o.threatPresent && (o.offspringAttacked || (resolute && o.underAttack));
        double morale = morale(o, previous.morale, resolute);
        State current = previous.state;

        // Explicit retaliation outranks even a raid boundary; neither branch waits for residence.
        boolean juvenileDefense = o.offspringAttacked && (!wildHerbivore || o.threatPresent);
        boolean heavyInjury = resolute && o.healthFraction > 0 && o.healthFraction <= HEAVY_INJURY;
        if (juvenileDefense || (heavyInjury && (!wildHerbivore || defending))) {
            return next(State.CORNERED_BERSERK, previous, morale);
        }
        if (raid && forcedEngagement(o)) {
            // Anchor / wave pressure requires a ready stance even without a valid target.
            return next(o.cornered ? State.CORNERED_BERSERK : State.FLANK_ENGAGE, previous, morale);
        }
        if (!o.threatPresent || (!raid && o.instinct == Instinct.UNKNOWN)) {
            return next(State.IDLE_PACK, previous, morale);
        }

        State proposed;
        if (o.instinct == Instinct.COLONY_CORE) {
            // Colony cores avoid initiation even if a boss. Only explicit overrides above attack.
            proposed = !raid && !resolute && panicking(current, morale)
                    ? State.PANIC_FLEE : State.HERBIVORE_ALERT;
            if (current != State.IDLE_PACK && current != State.HERBIVORE_ALERT && current != State.PANIC_FLEE) {
                return next(proposed, previous, morale);
            }
        } else if (wildHerbivore) {
            if (defending) {
                proposed = o.cornered ? State.CORNERED_BERSERK : State.FLANK_ENGAGE;
            } else {
                boolean frightened = o.underAttack || o.targetDistance <= (current == State.HERD_STAMPEDE ? 8 : 5);
                proposed = !resolute && frightened ? State.HERD_STAMPEDE : State.HERBIVORE_ALERT;
                // A stance's minimum residence cannot outlive its actual defensive target.
                if (keepCombatTarget(current)) return next(proposed, previous, morale);
            }
        } else {
            proposed = combat(o, previous, resolute, raid, morale);
        }

        if ((raid && wildOnly(current)) || (resolute && (wildEscape(current) || current == State.TACTICAL_RETREAT))) {
            return next(proposed, previous, morale);
        }
        return next(previous.ticksInState < minimumResidence(current) ? current : proposed, previous, morale);
    }

    private static boolean forcedEngagement(Observation o) {
        return o.raidPressure.anchorDistance >= RAID_ANCHOR_LIMIT
                || o.raidPressure.waveAlive <= RAID_FEW_BEASTS
                || (o.threatPresent && o.targetDistance >= RAID_TARGET_LIMIT);
    }

    private static State combat(Observation o, Memory previous, boolean resolute, boolean raid, double morale) {
        State current = previous.state;
        if (o.cornered && o.underAttack) return State.CORNERED_BERSERK;
        if (!resolute) {
            if (!raid && panicking(current, morale)) return State.PANIC_FLEE;
            boolean holdingRetreat = current == State.TACTICAL_RETREAT;
            if (o.healthFraction <= (holdingRetreat ? .48 : .40) || morale <= (holdingRetreat ? .50 : .42)) {
                return State.TACTICAL_RETREAT;
            }
        }
        if ((current == State.IDLE_PACK || current == State.HERBIVORE_ALERT) && !o.underAttack) {
            if (o.packSupport && o.targetDistance <= 26) return State.PACK_RALLY;
            if (!raid && o.targetDistance >= 5) return State.STALK_WARN;
        }

        boolean skirmisher = o.medium != Medium.GROUND || count(o.traitIds, AGILE) > 0;
        boolean holdingKite = current == State.SKIRMISH_KITE;
        return skirmisher && o.targetDistance >= (holdingKite ? 3 : 4) && o.targetDistance <= (holdingKite ? 18 : 16)
                ? State.SKIRMISH_KITE : State.FLANK_ENGAGE;
    }

    private static boolean panicking(State current, double morale) {
        return morale <= (current == State.PANIC_FLEE ? .42 : .30);
    }

    private static boolean wildOnly(State state) {
        return state == State.STALK_WARN || wildEscape(state);
    }

    private static boolean wildEscape(State state) {
        return state == State.PANIC_FLEE || state == State.HERD_STAMPEDE;
    }

    private static int minimumResidence(State state) {
        return switch (state) {
            case IDLE_PACK -> 0;
            case HERBIVORE_ALERT, FLANK_ENGAGE -> 12;
            case STALK_WARN -> 20;
            case PACK_RALLY, SKIRMISH_KITE -> 16;
            case HERD_STAMPEDE, TACTICAL_RETREAT, CORNERED_BERSERK, PANIC_FLEE -> 24;
        };
    }

    private static Decision next(State state, Memory previous, double morale) {
        int age = previous.ticksInState;
        return new Decision(new Memory(state, state != previous.state ? 0 : age + (age == Integer.MAX_VALUE ? 0 : 1), morale));
    }

    private static double morale(Observation o, double oldMorale, boolean resolute) {
        double pressure = .18 + .70 * o.healthFraction + (o.packSupport ? .12 : 0) + (resolute ? .12 : 0)
                - (o.underAttack ? .13 : 0) - (o.cornered ? .09 : 0)
                - .12 * count(o.traitIds, COWARD) + .11 * count(o.traitIds, FIERCE);
        return oldMorale * .65 + clamp(pressure, 0, 1) * .35;
    }

    private static int count(Set<String> traits, Set<String> known) {
        int count = 0;
        for (String id : known) {
            if (traits.contains(id) || traits.contains("guzhenren:" + id)) count++;
        }
        return count;
    }

    /** Candidates must be scoped by the caller to the same local pack. */
    public record AlphaCandidate(UUID id, int realm, boolean adult, double healthFraction, double morale) {
        public AlphaCandidate {
            Objects.requireNonNull(id, "id");
            checkRealm(realm);
            unitFraction(healthFraction, "healthFraction");
            unitFraction(morale, "morale");
        }
    }

    private static final Comparator<AlphaCandidate> ALPHA_ORDER = Comparator
            .comparingInt(AlphaCandidate::realm).thenComparingDouble(AlphaCandidate::healthFraction)
            .thenComparingDouble(AlphaCandidate::morale).reversed()
            .thenComparing(AlphaCandidate::id, BeastInstinctRules::compareIds);

    /** Higher realm, then more HP/morale; lowest unsigned UUID breaks an exact tie. */
    public static Optional<UUID> chooseAlpha(Collection<AlphaCandidate> candidates) {
        return candidates.stream().filter(c -> c.adult && c.healthFraction > 0)
                .min(ALPHA_ORDER).map(AlphaCandidate::id);
    }

    private static int compareIds(UUID a, UUID b) {
        int first = Long.compareUnsigned(a.getMostSignificantBits(), b.getMostSignificantBits());
        return first != 0 ? first : Long.compareUnsigned(a.getLeastSignificantBits(), b.getLeastSignificantBits());
    }

    public record Point(double x, double y, double z) {
        public Point {
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)) {
                throw new IllegalArgumentException("non-finite waypoint coordinate");
            }
        }

        private Point add(double dx, double dy, double dz) {
            return new Point(x + dx, y + dy, z + dz);
        }

        private double distance(Point other) {
            return Math.hypot(Math.hypot(x - other.x, z - other.z), y - other.y);
        }
    }

    private record Horizontal(double x, double z) {
        /** Stable +Z fallback even if the two points differ only in height. */
        static Horizontal from(Point origin, Point destination) {
            double dx = destination.x - origin.x, dz = destination.z - origin.z;
            if (!Double.isFinite(Math.hypot(dx, dz))) {
                dx = destination.x * .5 - origin.x * .5;
                dz = destination.z * .5 - origin.z * .5;
            }
            double max = Math.max(Math.abs(dx), Math.abs(dz));
            if (max == 0) return new Horizontal(0, 1);
            double nx = dx / max, nz = dz / max;
            double length = Math.hypot(nx, nz);
            return new Horizontal(nx / length, nz / length);
        }

        Point offset(Point center, double forward, double lateral, double vertical, Side side) {
            double signed = switch (side) { case LEFT -> -lateral; case RIGHT -> lateral; };
            return center.add(x * forward + z * signed, vertical, z * forward - x * signed);
        }
    }

    /** Proposal only: the caller checks path, footing, fluid, collisions and loaded chunks. */
    public static Point flankPoint(Medium medium, Point actor, Point target, Side side) {
        var out = Horizontal.from(target, actor);
        var center = new Point(target.x, actor.y, target.z);
        double height = target.y - actor.y;
        return switch (medium) {
            case GROUND -> out.offset(center, 3, 6, 0, side);
            case FLIGHT -> out.offset(center, 4, 7, clamp(height + 3, -4, 4), side);
            case WATER -> out.offset(center, 3, 5, clamp(height, -2, 2), side);
        };
    }

    /** Places a guard beside the approach lane rather than directly on top of the defended point. */
    public static Point guardPoint(Medium medium, Point anchor, Point threat, Side side) {
        var toward = Horizontal.from(anchor, threat);
        double height = threat.y - anchor.y;
        return switch (medium) {
            case GROUND -> toward.offset(anchor, 3, 2, 0, side);
            case FLIGHT -> toward.offset(anchor, 4, 3, clamp(height + 3, 1, 4), side);
            case WATER -> toward.offset(anchor, 3, 2, clamp(height, -2, 2), side);
        };
    }

    public static Optional<Point> retreatPoint(Medium medium, Point actor, Point threat, double distance) {
        return retreat(medium, actor, threat, distance, null, 0);
    }

    /**
     * Shortens an outward retreat along its ray to fit a spherical anchor. No proposal when
     * starting beyond the leash or when no meaningful step fits. Never snaps/snags toward anchor.
     */
    public static Optional<Point> retreatPoint(Medium medium, Point actor, Point threat, double distance,
                                               Point anchor, double maxAnchorDistance) {
        Objects.requireNonNull(anchor, "anchor");
        nonnegative(maxAnchorDistance, "maxAnchorDistance");
        return retreat(medium, actor, threat, distance, anchor, maxAnchorDistance);
    }

    private static Optional<Point> retreat(Medium medium, Point actor, Point threat, double distance,
                                            Point anchor, double maxAnchorDistance) {
        nonnegative(distance, "distance");
        double step = Math.min(distance, MAX_RETREAT_STEP);
        if (step < MIN_MOVEMENT || (anchor != null && actor.distance(anchor) > maxAnchorDistance)) {
            return Optional.empty();
        }
        var out = Horizontal.from(threat, actor);
        double height = actor.y - threat.y;
        double y = switch (medium) {
            case GROUND -> 0;
            case FLIGHT -> clamp(height + 2, -4, 4);
            case WATER -> clamp(height, -2, 2);
        };
        y = clamp(y, -step / 2, step / 2);
        double planar = Math.sqrt(step * step - y * y);
        double x = out.x * planar, z = out.z * planar;
        Point end = actor.add(x, y, z);
        if (anchor == null || end.distance(anchor) <= maxAnchorDistance) {
            return actor.distance(end) >= MIN_MOVEMENT ? Optional.of(end) : Optional.empty();
        }

        // The segment starts inside a convex sphere; the last legal point is bracketed.
        double low = 0, high = 1;
        Point candidate = actor;
        for (int i = 0; i < 32; i++) {
            double mid = (low + high) / 2;
            Point sample = actor.add(x * mid, y * mid, z * mid);
            if (sample.distance(anchor) <= maxAnchorDistance) {
                low = mid;
                candidate = sample;
            } else {
                high = mid;
            }
        }
        return actor.distance(candidate) < MIN_MOVEMENT ? Optional.empty() : Optional.of(candidate);
    }

    private static void checkRealm(int realm) {
        if (realm < -1 || realm > 4) throw new IllegalArgumentException("realm must be -1 through 4");
    }

    private static void unitFraction(double value, String name) {
        if (!Double.isFinite(value) || value < 0 || value > 1) {
            throw new IllegalArgumentException(name + " must be a finite fraction from 0 to 1");
        }
    }

    private static void nonnegative(double value, String name) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException(name + " must be finite and nonnegative");
        }
    }

    private static double clamp(double value, double minimum, double maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }
}
