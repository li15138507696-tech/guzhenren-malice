import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.guzhenren.malice.hundred.BeastInstinctRules;
import net.guzhenren.malice.hundred.BeastInstinctRules.AlphaCandidate;
import net.guzhenren.malice.hundred.BeastInstinctRules.Decision;
import net.guzhenren.malice.hundred.BeastInstinctRules.Memory;
import net.guzhenren.malice.hundred.BeastInstinctRules.Observation;
import net.guzhenren.malice.hundred.BeastInstinctRules.Point;
import net.guzhenren.malice.hundred.BeastInstinctRules.RaidPressure;
import net.guzhenren.malice.hundred.BeastInstinctRules.Side;
import net.guzhenren.malice.hundred.BeastTypes.Instinct;
import net.guzhenren.malice.hundred.BeastTypes.Medium;
import static net.guzhenren.malice.hundred.BeastInstinctRules.State.*;

public class BeastInstinctRulesTest {
    private static final List<String> FAILURES = new ArrayList<>();

    public static void main(String[] args) {
        run("target retention", BeastInstinctRulesTest::targetRetention);
        run("inclusive raid boundaries override dwell", BeastInstinctRulesTest::raidBoundaries);
        run("wild-only states cannot persist in raids", BeastInstinctRulesTest::raidInvariants);
        run("forced retaliation and rank immunity", BeastInstinctRulesTest::forcedRetaliation);
        run("wild herbivore and colony avoid initiating combat", BeastInstinctRulesTest::nature);
        run("severe injury cannot make a wild herbivore attack a sensed bystander", BeastInstinctRulesTest::innocentBystander);
        run("wild herbivore defense ends promptly and re-arms only for proven threats", BeastInstinctRulesTest::defenseProvenance);
        run("pack and predator use audible warning or rally before engaging", BeastInstinctRulesTest::packTactics);
        run("dwell, hysteresis and threat loss", BeastInstinctRulesTest::hysteresis);
        run("personality affects morale and skirmish choice", BeastInstinctRulesTest::personality);
        run("observation traits are stable snapshots", BeastInstinctRulesTest::traitCopy);
        run("alpha tie break is independent of input order", BeastInstinctRulesTest::alpha);
        run("flank and guard geometry mirrors sides and respects medium", BeastInstinctRulesTest::flankAndGuard);
        run("retreat uses bounded movement, anchor and vertical geometry", BeastInstinctRulesTest::retreat);
        if (!FAILURES.isEmpty()) throw new AssertionError(String.join("\n", FAILURES));
        System.out.println("BeastInstinctRulesTest PASS (14 behavior groups)");
    }

    private static void targetRetention() {
        for (var state : BeastInstinctRules.State.values()) {
            var decision = new Decision(new Memory(state, 0, .6));
            boolean expected = switch (state) {
                case IDLE_PACK, HERBIVORE_ALERT, HERD_STAMPEDE, PANIC_FLEE -> false;
                case STALK_WARN, PACK_RALLY, FLANK_ENGAGE, SKIRMISH_KITE, TACTICAL_RETREAT, CORNERED_BERSERK -> true;
            };
            eq(expected, BeastInstinctRules.keepCombatTarget(state));
            eq(expected, decision.keepCombatTarget());
        }
    }

    private static void raidBoundaries() {
        record Boundary(double targetDistance, double anchorDistance, int waveAlive) {}
        var freshRetreat = new Memory(TACTICAL_RETREAT, 0, .3);
        for (var boundary : List.of(
                new Boundary(40, 95.99, 3), new Boundary(39.99, 96, 3),
                new Boundary(39.99, 95.99, 2), new Boundary(39.99, 95.99, 1),
                new Boundary(39.99, 95.99, 0))) {
            var pressure = new RaidPressure(boundary.anchorDistance(), boundary.waveAlive());
            eq(boundary.waveAlive(), pressure.waveAlive());
            var obs = observation(Instinct.HERBIVORE, 1, false, .32, boundary.targetDistance(),
                    true, false, false, false, Set.of(), pressure);
            eq(FLANK_ENGAGE, BeastInstinctRules.decide(obs, freshRetreat).state());
        }
        try {
            new RaidPressure(20, -1);
            throw new AssertionError("negative waveAlive accepted");
        } catch (IllegalArgumentException expected) {
            // A live-beast count cannot be negative.
        }
        var inside = observation(Instinct.HERBIVORE, 1, false, .32, 39.99,
                true, false, false, false, Set.of(), new RaidPressure(95.99, 3));
        eq(TACTICAL_RETREAT, BeastInstinctRules.decide(inside, freshRetreat).state());
        var cornered = observation(Instinct.PREDATOR, 0, false, .8, 40,
                false, false, true, false, Set.of(), new RaidPressure(0, 3));
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(cornered, freshRetreat).state());
        for (var pressure : List.of(new RaidPressure(96, 3), new RaidPressure(20, 2))) {
            var noTarget = new Observation(Instinct.PREDATOR, Medium.GROUND, 0, false, .9, false, 0,
                    false, false, false, false, Set.of(), pressure);
            var ready = BeastInstinctRules.decide(noTarget, freshRetreat);
            eq(FLANK_ENGAGE, ready.state());
            eq(true, ready.keepCombatTarget()); // readiness only; the input had no target
        }
    }

    private static void raidInvariants() {
        var raid = new RaidPressure(20, 30);
        var healthy = observation(Instinct.PREDATOR, 0, false, .95, 22,
                false, false, false, false, Set.of(), raid);
        for (var previous : List.of(STALK_WARN, HERD_STAMPEDE, PANIC_FLEE)) {
            eq(FLANK_ENGAGE, BeastInstinctRules.decide(healthy, new Memory(previous, 0, .6)).state());
        }
        var hurt = observation(Instinct.PREDATOR, 0, false, .15, 9,
                true, false, false, false, Set.of(), raid);
        eq(TACTICAL_RETREAT, settle(hurt).state());
        var herd = observation(Instinct.HERBIVORE, 0, false, .90, 3,
                false, false, false, false, Set.of(), raid);
        eq(FLANK_ENGAGE, settle(herd).state());
    }

    private static void forcedRetaliation() {
        var freshAlert = new Memory(HERBIVORE_ALERT, 0, .05);
        var heavy = observation(Instinct.PREDATOR, 3, false, .30, 7,
                false, false, false, false, Set.of(), null);
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(heavy, freshAlert).state());
        var heavyBoss = observation(Instinct.COLONY_CORE, -1, true, .01, 7,
                false, false, false, false, Set.of(), null);
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(heavyBoss, freshAlert).state());
        var woundedWithoutTarget = new Observation(Instinct.PREDATOR, Medium.GROUND, 3, false, .30, false, 0,
                false, false, false, false, Set.of(), null);
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(woundedWithoutTarget, freshAlert).state());
        var noHealth = observation(Instinct.COLONY_CORE, -1, true, 0, 7,
                false, false, false, false, Set.of(), null);
        eq(HERBIVORE_ALERT, BeastInstinctRules.decide(noHealth, freshAlert).state());
        var inheritedRetreat = new Memory(TACTICAL_RETREAT, 0, .05);
        var above = observation(Instinct.PREDATOR, 4, false, .30001, 7,
                true, false, false, false, Set.of("danxiao_rushu", "weisuo_buqian"), null);
        eq(FLANK_ENGAGE, BeastInstinctRules.decide(above, inheritedRetreat).state());
        var bossAbove = observation(Instinct.COLONY_CORE, -1, true, .301, 3,
                true, false, false, false, Set.of("weimi_buzhen"), null);
        eq(HERBIVORE_ALERT, BeastInstinctRules.decide(bossAbove,
                new Memory(PANIC_FLEE, 0, 0)).state());
        var offspring = observation(Instinct.HERBIVORE, 0, false, 1, 9,
                false, true, false, false, Set.of(), null);
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(offspring, freshAlert).state());
        var forcedBoth = observation(Instinct.COLONY_CORE, 0, false, .9, 40,
                false, true, false, false, Set.of(), new RaidPressure(96, 1));
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(forcedBoth, freshAlert).state());
    }

    private static void nature() {
        var idle = new Observation(Instinct.HERBIVORE, Medium.GROUND, 0, false, .9,
                false, 0, false, false, false, true, Set.of(), null);
        eq(IDLE_PACK, settle(idle).state());
        var young = observation(Instinct.HERBIVORE, 2, false, .9, 4,
                false, false, false, false, Set.of(), null);
        eq(HERD_STAMPEDE, settle(young).state());
        var cautious = observation(Instinct.HERBIVORE, 1, false, .9, 10,
                false, false, false, false, Set.of(), null);
        eq(HERBIVORE_ALERT, settle(cautious).state());
        var older = observation(Instinct.HERBIVORE, 3, false, .9, 4,
                false, false, true, false, Set.of(), null);
        eq(HERBIVORE_ALERT, settle(older).state());
        var provoked = observation(Instinct.HERBIVORE, 3, false, .9, 4,
                true, false, false, false, Set.of(), null);
        eq(FLANK_ENGAGE, settle(provoked).state());
        var colonyBoss = observation(Instinct.COLONY_CORE, 4, true, .8, 4,
                true, false, true, true, Set.of("shouxing_dafa"), null);
        eq(HERBIVORE_ALERT, BeastInstinctRules.decide(colonyBoss,
                new Memory(FLANK_ENGAGE, 0, .9)).state());
        var colonyThreatened = observation(Instinct.COLONY_CORE, 0, false, .2, 4,
                true, false, false, false, Set.of(), null);
        eq(PANIC_FLEE, settle(colonyThreatened).state());
        var colonyRaid = observation(Instinct.COLONY_CORE, 0, false, .2, 4,
                true, false, false, false, Set.of(), new RaidPressure(0, 30));
        eq(HERBIVORE_ALERT, settle(colonyRaid).state());
        var forcedColony = observation(Instinct.COLONY_CORE, 4, true, .8, 4,
                true, false, false, false, Set.of(), new RaidPressure(0, 2));
        eq(FLANK_ENGAGE, BeastInstinctRules.decide(forcedColony, Memory.initial()).state());
        var unknown = observation(Instinct.UNKNOWN, -1, false, .8, 4,
                true, false, false, false, Set.of(), null);
        eq(IDLE_PACK, settle(unknown).state());
    }

    private static void innocentBystander() {
        for (boolean bossTagged : new boolean[]{false, true}) {
            var sensedOnly = observation(Instinct.HERBIVORE, 4, bossTagged, .30, 3,
                    false, false, true, true, Set.of(), null);
            var reaction = BeastInstinctRules.decide(sensedOnly, Memory.initial());
            eq(HERBIVORE_ALERT, reaction.state());
            eq(false, reaction.keepCombatTarget());
        }
        var noTarget = new Observation(Instinct.HERBIVORE, Medium.FLIGHT, 3, false, .21,
                false, 0, false, false, false, false, Set.of(), null);
        eq(IDLE_PACK, BeastInstinctRules.decide(noTarget, Memory.initial()).state());
        var siegeTarget = observation(Instinct.HERBIVORE, 4, true, .30, 3,
                false, false, false, false, Set.of(), new RaidPressure(20, 4));
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(siegeTarget, Memory.initial()).state());
    }

    private static void defenseProvenance() {
        var attacker = observation(Instinct.HERBIVORE, 3, false, .25, 5,
                true, false, false, false, Set.of(), null);
        var selfDefense = BeastInstinctRules.decide(attacker, Memory.initial());
        eq(CORNERED_BERSERK, selfDefense.state());
        var stranger = observation(Instinct.HERBIVORE, 3, false, .25, 5,
                false, false, false, false, Set.of(), null);
        var sourceLost = BeastInstinctRules.decide(stranger, selfDefense.memory());
        eq(HERBIVORE_ALERT, sourceLost.state());
        eq(false, sourceLost.keepCombatTarget());
        eq(CORNERED_BERSERK, BeastInstinctRules.decide(attacker, sourceLost.memory()).state());

        // A recent genuine defense also cannot transfer to a bystander above the health trigger.
        var lightInjury = observation(Instinct.HERBIVORE, 3, false, .9, 5,
                true, false, false, false, Set.of(), null);
        var flank = BeastInstinctRules.decide(lightInjury, Memory.initial());
        eq(FLANK_ENGAGE, flank.state());
        var replaced = observation(Instinct.HERBIVORE, 3, false, .9, 5,
                false, false, false, false, Set.of(), null);
        eq(HERBIVORE_ALERT, BeastInstinctRules.decide(replaced, flank.memory()).state());

        var alarm = observation(Instinct.HERBIVORE, 1, false, .9, 4,
                false, true, false, false, Set.of(), null);
        var protectsYoung = BeastInstinctRules.decide(alarm, Memory.initial());
        eq(CORNERED_BERSERK, protectsYoung.state());
        var stillHurtButAlarmExpired = observation(Instinct.HERBIVORE, 1, false, .9, 4,
                true, false, false, false, Set.of(), null);
        eq(HERD_STAMPEDE, BeastInstinctRules.decide(stillHurtButAlarmExpired, protectsYoung.memory()).state());
        var lostAlarmTarget = new Observation(Instinct.HERBIVORE, Medium.GROUND, 1, false, .9,
                false, 0, false, true, false, false, Set.of(), null);
        eq(IDLE_PACK, BeastInstinctRules.decide(lostAlarmTarget, protectsYoung.memory()).state());
    }

    private static void packTactics() {
        var solitary = observation(Instinct.PREDATOR, 0, false, .9, 10,
                false, false, false, false, Set.of(), null);
        eq(STALK_WARN, BeastInstinctRules.decide(solitary, Memory.initial()).state());
        eq(FLANK_ENGAGE, settle(solitary).state());
        var pack = observation(Instinct.PREDATOR, 0, false, .9, 10,
                false, false, false, true, Set.of(), null);
        eq(PACK_RALLY, BeastInstinctRules.decide(pack, Memory.initial()).state());
        eq(FLANK_ENGAGE, settle(pack).state());
        ok(settle(pack).memory().morale() > settle(solitary).memory().morale(), "nearby pack supports morale");
    }

    private static void hysteresis() {
        var press = predator(.45, 9, Set.of("dongru_tuotu"));
        var recovering = predator(.85, 9, Set.of("dongru_tuotu"));
        var fresh = BeastInstinctRules.decide(recovering, new Memory(TACTICAL_RETREAT, 0, .70));
        eq(TACTICAL_RETREAT, fresh.state());
        eq(1, fresh.memory().ticksInState());
        eq(TACTICAL_RETREAT, BeastInstinctRules.decide(press, new Memory(TACTICAL_RETREAT, 100, .70)).state());
        eq(SKIRMISH_KITE, BeastInstinctRules.decide(recovering, new Memory(TACTICAL_RETREAT, 100, .70)).state());
        var rangeBoundary = predator(.9, 17, Set.of("jianbu_rufei"));
        eq(SKIRMISH_KITE, BeastInstinctRules.decide(rangeBoundary, new Memory(SKIRMISH_KITE, 100, .8)).state());
        eq(FLANK_ENGAGE, BeastInstinctRules.decide(rangeBoundary, new Memory(FLANK_ENGAGE, 100, .8)).state());
        eq(FLANK_ENGAGE, BeastInstinctRules.decide(predator(.9, 19, Set.of("jianbu_rufei")),
                new Memory(SKIRMISH_KITE, 100, .8)).state());
        var absent = new Observation(Instinct.PREDATOR, Medium.GROUND, 0, false, .65,
                false, 500, false, false, false, false, Set.of(), new RaidPressure(0, 30));
        eq(IDLE_PACK, BeastInstinctRules.decide(absent, new Memory(FLANK_ENGAGE, 0, .6)).state());
        var longLived = BeastInstinctRules.decide(absent, new Memory(IDLE_PACK, Integer.MAX_VALUE, .6));
        eq(Integer.MAX_VALUE, longLived.memory().ticksInState());
    }

    private static void personality() {
        var base = settle(predator(.65, 9, Set.of()));
        for (String coward : Set.of("danxiao_rushu", "weisuo_buqian", "chouchu_buqian", "weimi_buzhen")) {
            ok(settle(predator(.65, 9, Set.of(coward))).memory().morale() < base.memory().morale(),
                    coward + " lowers courage");
        }
        var cowardice = Set.of("danxiao_rushu", "weisuo_buqian", "chouchu_buqian");
        eq(FLANK_ENGAGE, base.state());
        eq(PANIC_FLEE, settle(predator(.65, 9, cowardice)).state());
        var baseWounded = settle(predator(.43, 9, Set.of()));
        eq(TACTICAL_RETREAT, baseWounded.state());
        for (String fierce : Set.of("shouxing_dafa", "kuangye_zhixin", "nuqi_chongchong", "yexing_nangai")) {
            var ferocious = settle(predator(.43, 9, Set.of(fierce)));
            ok(ferocious.memory().morale() > baseWounded.memory().morale(), fierce + " increases ferocity");
            eq(FLANK_ENGAGE, ferocious.state());
        }
        for (String agile : Set.of("dongru_tuotu", "jianbu_rufei")) {
            eq(SKIRMISH_KITE, settle(predator(.9, 9, Set.of(agile))).state());
        }
        var flying = new Observation(Instinct.PREDATOR, Medium.FLIGHT, 0, false, .9, true, 9,
                true, false, false, false, Set.of(), null);
        var aquatic = new Observation(Instinct.PREDATOR, Medium.WATER, 0, false, .9, true, 9,
                true, false, false, false, Set.of(), null);
        eq(SKIRMISH_KITE, settle(flying).state());
        eq(SKIRMISH_KITE, settle(aquatic).state());
        double bare = settle(predator(.65, 9, Set.of("danxiao_rushu"))).memory().morale();
        near(bare, settle(predator(.65, 9, Set.of("guzhenren:danxiao_rushu"))).memory().morale());
        near(bare, settle(predator(.65, 9, Set.of("danxiao_rushu", "guzhenren:danxiao_rushu"))).memory().morale());
        near(base.memory().morale(), settle(predator(.65, 9, Set.of("other:danxiao_rushu"))).memory().morale());
    }

    private static void traitCopy() {
        var traits = new java.util.HashSet<>(Set.of("dongru_tuotu"));
        var snapshot = predator(.9, 9, traits);
        traits.clear();
        eq(SKIRMISH_KITE, settle(snapshot).state());
        try {
            snapshot.traitIds().clear();
            throw new AssertionError("snapshot trait accessor is mutable");
        } catch (UnsupportedOperationException expected) {
            // The decision engine must not read a mutable backing set.
        }
    }

    private static void alpha() {
        var smallest = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var signBit = UUID.fromString("80000000-0000-0000-0000-000000000000");
        var weak = UUID.fromString("00000000-0000-0000-0000-000000000000");
        var roster = new ArrayList<>(List.of(
                new AlphaCandidate(weak, 1, true, 1, 1),
                new AlphaCandidate(new UUID(0, 2), 4, false, 1, 1),
                new AlphaCandidate(new UUID(0, 3), 4, true, 0, 1),
                new AlphaCandidate(new UUID(0, 4), 3, true, .5, 1),
                new AlphaCandidate(new UUID(0, 5), 3, true, .8, .6),
                new AlphaCandidate(signBit, 3, true, .8, .7),
                new AlphaCandidate(new UUID(0, Long.MIN_VALUE), 3, true, .8, .7),
                new AlphaCandidate(smallest, 3, true, .8, .7)));
        eq(smallest, BeastInstinctRules.chooseAlpha(roster).orElseThrow());
        java.util.Collections.reverse(roster);
        eq(smallest, BeastInstinctRules.chooseAlpha(roster).orElseThrow());
        eq(true, BeastInstinctRules.chooseAlpha(List.of()).isEmpty());
    }

    private static void flankAndGuard() {
        var actor = new Point(0, 10, 10);
        var target = new Point(0, 50, 0);
        var left = BeastInstinctRules.flankPoint(Medium.GROUND, actor, target, Side.LEFT);
        var right = BeastInstinctRules.flankPoint(Medium.GROUND, actor, target, Side.RIGHT);
        ok(left.x() < 0 && right.x() > 0, "ground flanks opposite sides of approach");
        near(-left.x(), right.x());
        near(left.z(), right.z());
        near(10, left.y());
        var air = BeastInstinctRules.flankPoint(Medium.FLIGHT, actor, target, Side.RIGHT);
        var water = BeastInstinctRules.flankPoint(Medium.WATER, actor, target, Side.RIGHT);
        ok(air.y() > 10 && air.y() <= 14, "flying flank climbs only inside cap");
        ok(water.y() > 10 && water.y() <= 12, "water flank changes depth only inside cap");
        for (var medium : Medium.values()) {
            var same = BeastInstinctRules.flankPoint(medium, actor, actor, Side.RIGHT);
            ok(Math.hypot(same.x() - actor.x(), same.z() - actor.z()) > 0, "coincident flank is still usable");
            var guard = BeastInstinctRules.guardPoint(medium, actor, target, Side.RIGHT);
            ok(distance(actor, guard) <= 8, "guard is near the defended point");
            var mirrorGuard = BeastInstinctRules.guardPoint(medium, actor, target, Side.LEFT);
            near(guard.x(), -mirrorGuard.x());
            near(guard.y(), mirrorGuard.y());
            near(guard.z(), mirrorGuard.z());
        }
        near(10, BeastInstinctRules.guardPoint(Medium.GROUND, actor, target, Side.RIGHT).y());
        ok(BeastInstinctRules.guardPoint(Medium.FLIGHT, actor, target, Side.RIGHT).y() > 10, "air guard stays above anchor");
        near(12, BeastInstinctRules.guardPoint(Medium.WATER, actor, target, Side.RIGHT).y());
    }

    private static void retreat() {
        var anchor = new Point(0, 0, 0);
        var actor = new Point(88, 0, 0);
        var threat = new Point(50, 8, 0);
        var plain = BeastInstinctRules.retreatPoint(Medium.GROUND, actor, threat, 100).orElseThrow();
        near(100, plain.x());
        near(0, plain.y());
        var leashed = BeastInstinctRules.retreatPoint(Medium.GROUND, actor, threat, 100, anchor, 96).orElseThrow();
        near(96, leashed.x());
        near(0, leashed.y());
        ok(distance(anchor, leashed) <= 96, "the leashed point is never outside its radius");
        eq(true, BeastInstinctRules.retreatPoint(Medium.GROUND, new Point(96, 0, 0), threat, 10, anchor, 96).isEmpty());
        eq(true, BeastInstinctRules.retreatPoint(Medium.GROUND, new Point(97, 0, 0), threat, 10, anchor, 96).isEmpty());
        eq(true, BeastInstinctRules.retreatPoint(Medium.GROUND, actor, threat, 0).isEmpty());
        var elevated = new Point(0, 95, 0);
        var elevatedTarget = new Point(0, 100, 0);
        var cross = BeastInstinctRules.retreatPoint(Medium.GROUND, elevated, elevatedTarget, 100, anchor, 96).orElseThrow();
        near(95, cross.y());
        ok(cross.z() > 0 && distance(anchor, cross) <= 96, "ground leash includes vertical offset");
        for (var medium : List.of(Medium.WATER, Medium.FLIGHT)) {
            var away = BeastInstinctRules.retreatPoint(medium, anchor, elevatedTarget, 10).orElseThrow();
            ok(away.y() < 0 && away.y() >= (medium == Medium.WATER ? -2 : -4), "retreat uses a limited vertical offset");
            ok(distance(anchor, away) <= 10.000001, "vertical offset does not exceed total step budget");
        }
        var coincident = BeastInstinctRules.retreatPoint(Medium.GROUND, anchor, anchor, 10).orElseThrow();
        near(10, distance(anchor, coincident));
    }

    private static Observation predator(double health, double distance, Set<String> traits) {
        return observation(Instinct.PREDATOR, 0, false, health, distance, true, false, false, false, traits, null);
    }

    private static Observation observation(Instinct instinct, int realm, boolean boss, double health, double distance,
                                           boolean attacked, boolean youngAttacked, boolean cornered, boolean support,
                                           Set<String> traits, RaidPressure raid) {
        return new Observation(instinct, Medium.GROUND, realm, boss, health, true, distance,
                attacked, youngAttacked, cornered, support, traits, raid);
    }

    private static Decision settle(Observation observation) {
        var decision = BeastInstinctRules.decide(observation, Memory.initial());
        for (int i = 0; i < 30; i++) decision = BeastInstinctRules.decide(observation, decision.memory());
        return decision;
    }

    private static double distance(Point a, Point b) {
        return Math.hypot(Math.hypot(a.x() - b.x(), a.z() - b.z()), a.y() - b.y());
    }

    private static void run(String name, Runnable test) {
        try { test.run(); }
        catch (AssertionError error) { FAILURES.add(name + ": " + error.getMessage()); }
    }

    private static void eq(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("expected " + expected + " but was " + actual);
    }

    private static void near(double expected, double actual) {
        if (!Double.isFinite(actual) || Math.abs(expected - actual) > 1e-6) {
            throw new AssertionError("expected " + expected + " but was " + actual);
        }
    }

    private static void ok(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }
}
