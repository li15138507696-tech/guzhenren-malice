import net.guzhenren.malice.hundred.BeastTypes;
import net.guzhenren.malice.hundred.HundredRealms;

public class BeastTypesTest {
    public static void main(String[] args) {
        // Every raid-pool beast must have an explicit archetype: no silent STRENGTH fallback
        // for something that actually spawns.
        int total = 0;
        java.util.Set<BeastTypes.Type> seen = java.util.EnumSet.noneOf(BeastTypes.Type.class);
        for (int rank = 0; rank < 5; rank++) {
            for (String id : HundredRealms.pool(rank)) {
                total++;
                eq(rank, HundredRealms.rank(id));
                if (!BeastTypes.known(id)) throw new AssertionError("pool beast without archetype: " + id);
                seen.add(BeastTypes.type(id));
            }
        }
        eq(32, total);
        eq(BeastTypes.Type.values().length, seen.size());
        eq(BeastTypes.Type.SPEED, BeastTypes.type("dian_lang"));
        eq(BeastTypes.Type.DEFENSE, BeastTypes.type("yan_xu_quan"));
        eq(BeastTypes.Type.STRENGTH, BeastTypes.type("xiong"));
        eq(BeastTypes.Type.GROUP, BeastTypes.type("dilaoleiguantoulang"));
        eq(BeastTypes.Type.FLIGHT, BeastTypes.type("ji_feng_lve_yun_diao"));
        eq(BeastTypes.Type.SPECIAL, BeastTypes.type("lei_dian_lang"));
        eq(BeastTypes.Type.POISON, BeastTypes.type("shi_ying_she"));
        // Namespaced form and unknown IDs.
        eq(BeastTypes.Type.SPEED, BeastTypes.type("guzhenren:bao"));
        eq(BeastTypes.Type.STRENGTH, BeastTypes.type("not_a_beast"));
        if (BeastTypes.known("not_a_beast")) throw new AssertionError("unknown id reported as known");
        // Parsing accepts enum names and Chinese labels.
        eq(BeastTypes.Type.SPEED, BeastTypes.parse("speed"));
        eq(BeastTypes.Type.SPEED, BeastTypes.parse("速度"));
        eq(BeastTypes.Type.DEFENSE, BeastTypes.parse("  Defense "));
        eq(null, BeastTypes.parse("bogus"));
        eq(null, BeastTypes.parse(null));
        // Trait whitelists stay inside the l2hostility namespace and are non-empty.
        for (BeastTypes.Type t : BeastTypes.Type.values()) {
            if (t.traits().isEmpty()) throw new AssertionError("empty trait list: " + t);
            for (String trait : t.traits()) {
                if (!trait.startsWith("l2hostility:")) throw new AssertionError("non-L2 trait: " + trait);
            }
            if (t.speedMul() <= 0) throw new AssertionError("non-positive speed: " + t);
            if (t.knockbackResist() < 0 || t.knockbackResist() >= 1) throw new AssertionError("bad knockback: " + t);
            if (t.attackMul() <= 0) throw new AssertionError("non-positive attack: " + t);
        }
        // Overrides replace the built-in table and report invalid lines instead of ignoring them.
        var rejected = BeastTypes.overrides(java.util.List.of("hui_lang=DEFENSE", "bao=速度", "garbage", "=SPEED", "x=UNKNOWN"));
        eq(3, rejected.size());
        eq(BeastTypes.Type.DEFENSE, BeastTypes.type("hui_lang"));
        eq(BeastTypes.Type.SPEED, BeastTypes.type("bao"));
        if (!BeastTypes.known("hui_lang")) throw new AssertionError("override should mark id known");
        // Clearing restores the built-in table.
        BeastTypes.overrides(java.util.List.of());
        eq(BeastTypes.Type.SPEED, BeastTypes.type("hui_lang"));
        System.out.println("BeastTypesTest PASS");
    }

    private static void eq(Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError("expected " + expected + " but was " + actual);
    }
}
