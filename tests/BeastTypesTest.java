import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import net.guzhenren.malice.hundred.BeastTypes;
import net.guzhenren.malice.hundred.HundredRealms;

public class BeastTypesTest {
    private static final Set<String> NATIVE_FLYERS = Set.of(
            "biao", "qiliu_he", "lan_feng_sun", "anduodiao", "fengyun_he", "feng_huo_ying",
            "lingbohe", "lueshiying", "lie_gang_feng_ying", "yao_guang_feng_sun", "qiebaoxuanying",
            "xueyingxionghe", "ji_feng_lve_yun_diao", "shentouguiduoxiao", "yinyangshengsihe",
            "xuefu", "xuxuyifu", "daochixuefu", "xueyuxingfu", "lixuemofu");
    private static final Set<String> ICE_SHARKS = Set.of(
            "bing_jiao_sha", "bing_lin_sha", "xuan_shuang_bing_sha", "han_yuan_bing_sha", "bing_po_long_wen_sha");
    private static final Set<String> HERBIVORES = Set.of(
            "lu", "rongwenlu", "lianchenlu", "liandingjielu", "qianlianguichenlu",
            "shuilingyang", "bishuiling", "yuanyuelin", "cangyuelingjun", "hhongtaofuhailing",
            "qiliu_he", "fengyun_he", "lingbohe", "mumeishujing_1", "mumeishujing_2",
            "mumeishujing_3", "mumeishujing_4", "mumeishujing_5");
    private static final Set<String> NOT_REGISTERED_104 = Set.of("jiang_shi_gu_xiu", "jiangshiguxiusizhuan");

    public static void main(String[] args) throws IOException {
        exactTypesRecognizeNativeAndTierIdentifiers();
        nativeEcologyRequiresExplicitSpecies();
        heuristicDoesNotEnrolAnEntityInEcology();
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
        var rejected = BeastTypes.overrides(List.of("hui_lang=DEFENSE", "bao=速度", "wang_yi=力量",
                "bing_jiao_sha=力量", "test_lei_lang=毒素", "garbage", "=SPEED", "x=UNKNOWN"));
        eq(3, rejected.size());
        eq(BeastTypes.Type.DEFENSE, BeastTypes.type("hui_lang"));
        eq(BeastTypes.Type.SPEED, BeastTypes.type("bao"));
        eq(BeastTypes.Type.STRENGTH, BeastTypes.type("wang_yi"));
        eq(BeastTypes.Instinct.COLONY_CORE, BeastTypes.instinct("wang_yi"));
        eq(BeastTypes.Type.STRENGTH, BeastTypes.type("bing_jiao_sha"));
        eq(BeastTypes.Medium.WATER, BeastTypes.medium("bing_jiao_sha"));
        eq(BeastTypes.Type.POISON, BeastTypes.inferType("test_lei_lang"));
        eq(BeastTypes.Instinct.UNKNOWN, BeastTypes.instinct("test_lei_lang"));
        if (!BeastTypes.known("hui_lang")) throw new AssertionError("override should mark id known");
        // Clearing restores the built-in table.
        BeastTypes.overrides(java.util.List.of());
        eq(BeastTypes.Type.SPEED, BeastTypes.type("hui_lang"));
        System.out.println("BeastTypesTest PASS");
    }

    private static void exactTypesRecognizeNativeAndTierIdentifiers() throws IOException {
        for (String id : NATIVE_FLYERS) eq(BeastTypes.Type.FLIGHT, BeastTypes.type("guzhenren:" + id), id);
        for (String id : ICE_SHARKS) eq(BeastTypes.Type.SPEED, BeastTypes.type(id), id);
        eq(BeastTypes.Type.FLIGHT, BeastTypes.type("yinyangshengsihedilao"));
        eq(BeastTypes.Type.GROUP, BeastTypes.type("wang_yi"));

        Set<String> catalogue = catalogue();
        Set<String> rawTierIds = rawTierIds();
        Set<String> registered104 = Set.copyOf(Files.readAllLines(Path.of("tools", "entities-10.4.txt")));
        eq(91, catalogue.size());
        eq(105, rawTierIds.size());
        eq(Set.of(), catalogue.stream().filter(id -> !registered104.contains(id)).collect(java.util.stream.Collectors.toSet()));
        eq(NOT_REGISTERED_104, rawTierIds.stream().filter(id -> !registered104.contains(id)).collect(java.util.stream.Collectors.toSet()));
        Set<String> requiredExactIds = new HashSet<>(catalogue);
        requiredExactIds.addAll(rawTierIds);
        for (String id : requiredExactIds) eq(true, BeastTypes.known("guzhenren:" + id), id);
    }

    private static void nativeEcologyRequiresExplicitSpecies() throws IOException {
        Set<String> catalogue = catalogue();
        int herbivores = 0, predators = 0, flyers = 0, aquatic = 0;
        for (String id : catalogue) {
            BeastTypes.Instinct instinct = BeastTypes.instinct("guzhenren:" + id);
            BeastTypes.Medium medium = BeastTypes.medium("guzhenren:" + id);
            eq(HERBIVORES.contains(id) ? BeastTypes.Instinct.HERBIVORE : BeastTypes.Instinct.PREDATOR, instinct, id);
            eq(NATIVE_FLYERS.contains(id) ? BeastTypes.Medium.FLIGHT :
                    ICE_SHARKS.contains(id) ? BeastTypes.Medium.WATER : BeastTypes.Medium.GROUND, medium, id);
            if (instinct == BeastTypes.Instinct.HERBIVORE) herbivores++;
            if (instinct == BeastTypes.Instinct.PREDATOR) predators++;
            if (medium == BeastTypes.Medium.FLIGHT) flyers++;
            if (medium == BeastTypes.Medium.WATER) aquatic++;
        }
        eq(18, herbivores);
        eq(73, predators);
        eq(20, flyers);
        eq(5, aquatic);
        eq(BeastTypes.Medium.FLIGHT, BeastTypes.medium("yinyangshengsihedilao"));
        eq(BeastTypes.Instinct.COLONY_CORE, BeastTypes.instinct("guzhenren:wang_yi"));
        Set<String> tierOnly = rawTierIds();
        tierOnly.removeAll(catalogue);
        tierOnly.remove("wang_yi");
        for (String id : tierOnly) eq(BeastTypes.Instinct.UNKNOWN, BeastTypes.instinct(id), id);
    }

    private static void heuristicDoesNotEnrolAnEntityInEcology() {
        eq(BeastTypes.Type.STRENGTH, BeastTypes.type("test_lei_lang"));
        eq(BeastTypes.Type.SPEED, BeastTypes.inferType("guzhenren:test_lei_lang"));
        eq(BeastTypes.Type.FLIGHT, BeastTypes.inferType("test_ying"));
        eq(BeastTypes.Type.SPEED, BeastTypes.inferType("test_bing_sha"));
        eq(BeastTypes.Type.DEFENSE, BeastTypes.inferType("test_xuangui"));
        eq(BeastTypes.Type.POISON, BeastTypes.inferType("test_she"));
        eq(BeastTypes.Type.FLIGHT, BeastTypes.inferType("minecraft:bat"));
        eq(BeastTypes.Type.POISON, BeastTypes.inferType("minecraft:cave_spider"));
        eq(BeastTypes.Type.DEFENSE, BeastTypes.inferType("minecraft:turtle"));
        eq(BeastTypes.Type.SPEED, BeastTypes.inferType("mod:frost_shark"));
        eq(BeastTypes.Type.FLIGHT, BeastTypes.inferType("mod:storm_eagle"));
        eq(BeastTypes.Type.SPEED, BeastTypes.inferType("mod:dire_wolf"));
        eq(BeastTypes.Type.SPECIAL, BeastTypes.inferType("mod:necromancer"));
        eq(BeastTypes.Type.STRENGTH, BeastTypes.inferType("mod:biao"));
        eq(BeastTypes.Type.SPEED, BeastTypes.inferType("other:lei_dian_lang"));
        eq(BeastTypes.Type.STRENGTH, BeastTypes.inferType("test_ying_texiao"));
        eq(BeastTypes.Type.STRENGTH, BeastTypes.inferType(null));
        // Guessed archetypes cannot add known, ecology-eligible, or alternate-movement entities.
        for (String id : new String[]{"test_lei_lang", "test_bing_sha", "test_ying", "other:biao", "minecraft:bat", "mod:frost_shark",
                "guzhenren:guzhenren:biao", "tieguanyingxuying", "huli_4huanxiang", null}) {
            eq(false, BeastTypes.known(id), id);
            eq(BeastTypes.Instinct.UNKNOWN, BeastTypes.instinct(id), id);
            eq(BeastTypes.Medium.GROUND, BeastTypes.medium(id), id);
        }
        // Exact baseline typing takes precedence over a family guess (e.g. a thunder wolf).
        eq(BeastTypes.Type.SPECIAL, BeastTypes.inferType("guzhenren:lei_dian_lang"));
    }

    private static Set<String> catalogue() {
        Set<String> ids = new HashSet<>();
        for (int rank = 0; rank < 5; rank++) ids.addAll(HundredRealms.catalogue(rank));
        return ids;
    }

    private static Set<String> rawTierIds() throws IOException {
        Set<String> ids = new HashSet<>();
        Path tags = Path.of("src", "main", "resources", "data", "guzhenren", "tags", "entity_type");
        Pattern nativeId = Pattern.compile("\"guzhenren:([a-z0-9_]+)\"");
        for (String tier : List.of("normal", "elite", "boss")) {
            var found = nativeId.matcher(Files.readString(tags.resolve("malice_" + tier + ".json")));
            while (found.find()) ids.add(found.group(1));
        }
        return ids;
    }

    private static void eq(Object expected, Object actual) {
        eq(expected, actual, "");
    }

    private static void eq(Object expected, Object actual, String context) {
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError(context + ": expected " + expected + " but was " + actual);
    }
}
