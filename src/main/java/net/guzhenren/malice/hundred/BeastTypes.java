package net.guzhenren.malice.hundred;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Combat archetypes and ecological metadata. Pure Java so offline tests can cover these
 * classifications without a game classpath.
 *
 * <p>Exact IDs come from the 91 native beasts in {@link HundredRealms} and the three
 * {@code malice_*} tier tags. Those tags also contain mission units and legacy variants;
 * typing them does not include them in the native ecology or the raid candidate pool.
 */
public final class BeastTypes {
    public enum Medium { GROUND, FLIGHT, WATER }

    public enum Instinct { PREDATOR, HERBIVORE, COLONY_CORE, UNKNOWN }

    public enum Type {
        STRENGTH("力量", "重击与高杀伤，行动迟缓"),
        SPEED("速度", "高速突进，低护甲"),
        POISON("毒素", "命中附毒，持续削弱"),
        FLIGHT("飞行", "空中缠斗，俯冲攻击"),
        DEFENSE("防御", "高护甲高击退抗性"),
        GROUP("群体", "为同伴加速，靠成群压制"),
        SPECIAL("特殊", "施法型，词条更危险");

        public final String cn;
        public final String note;

        Type(String cn, String note) {
            this.cn = cn;
            this.note = note;
        }

        /** Trait IDs that may be granted to this archetype. Only IDs already used by 1.4.2 data. */
        public List<String> traits() {
            return switch (this) {
                case STRENGTH -> List.of("l2hostility:tank", "l2hostility:counter_strike");
                case SPEED -> List.of("l2hostility:speedy", "l2hostility:counter_strike");
                case POISON -> List.of("l2hostility:regenerate", "l2hostility:tank");
                case FLIGHT -> List.of("l2hostility:speedy", "l2hostility:regenerate");
                case DEFENSE -> List.of("l2hostility:tank", "l2hostility:regenerate");
                case GROUP -> List.of("l2hostility:speedy", "l2hostility:tank", "l2hostility:counter_strike");
                case SPECIAL -> List.of("l2hostility:reprint", "l2hostility:killer_aura");
            };
        }

        public double speedMul() {
            return switch (this) {
                case STRENGTH -> 0.95;
                case SPEED -> 1.20;
                case POISON -> 1.00;
                case FLIGHT -> 1.15;
                case DEFENSE -> 0.85;
                case GROUP -> 1.10;
                case SPECIAL -> 1.00;
            };
        }

        public double knockbackResist() {
            return switch (this) {
                case STRENGTH -> 0.30;
                case SPEED -> 0.00;
                case POISON -> 0.10;
                case FLIGHT -> 0.00;
                case DEFENSE -> 0.50;
                case GROUP -> 0.10;
                case SPECIAL -> 0.15;
            };
        }

        public double armorBonus() {
            return switch (this) {
                case STRENGTH -> 2;
                case SPEED -> 0;
                case POISON -> 0;
                case FLIGHT -> 0;
                case DEFENSE -> 8;
                case GROUP -> 2;
                case SPECIAL -> 4;
            };
        }

        public double attackMul() {
            return switch (this) {
                case STRENGTH -> 1.15;
                case SPEED -> 1.00;
                case POISON -> 0.95;
                case FLIGHT -> 1.00;
                case DEFENSE -> 0.95;
                case GROUP -> 1.00;
                case SPECIAL -> 1.10;
            };
        }
    }

    // The species and their translated names are indexed in docs/reference/beast-tiers-supplied.md.
    private static final Set<String> ICE_SHARKS = Set.of(
            "bing_jiao_sha", "bing_lin_sha", "xuan_shuang_bing_sha", "han_yuan_bing_sha", "bing_po_long_wen_sha");
    private static final Set<String> FLYERS = Set.of(
            // Winged tiger.
            "biao",
            // The 14 birds and 5 bats in the native catalogue.
            "lan_feng_sun", "qiliu_he", "anduodiao", "feng_huo_ying", "fengyun_he", "lie_gang_feng_ying",
            "lingbohe", "lueshiying", "qiebaoxuanying", "xueyingxionghe", "yao_guang_feng_sun",
            "ji_feng_lve_yun_diao", "shentouguiduoxiao", "yinyangshengsihe",
            "xuefu", "xuxuyifu", "daochixuefu", "xueyuxingfu", "lixuemofu",
            // Legacy dungeon variant in the elite tag; not in the 91-beast ecology.
            "yinyangshengsihedilao");
    private static final Set<String> HERBIVORES = Set.of(
            "lu", "rongwenlu", "lianchenlu", "liandingjielu", "qianlianguichenlu",
            "shuilingyang", "bishuiling", "yuanyuelin", "cangyuelingjun", "hhongtaofuhailing",
            "qiliu_he", "fengyun_he", "lingbohe",
            "mumeishujing_1", "mumeishujing_2", "mumeishujing_3", "mumeishujing_4", "mumeishujing_5");
    private static final String COLONY_CORE = "wang_yi";
    private static final Pattern HINT_ID = Pattern.compile("(?:[a-z0-9_.-]+:)?([a-z0-9_/.-]+)");
    private static final Map<String, Type> TABLE = build();
    private static final Map<String, Type> OVERRIDES = new HashMap<>();

    private BeastTypes() {}

    private static Map<String, Type> build() {
        Map<String, Type> map = new HashMap<>();
        // Realm 0 - ordinary beasts
        put(map, Type.SPEED, "hui_lang", "tu_quan", "dian_lang", "tu_lang", "bao");
        put(map, Type.STRENGTH, "xiong", "hui_xiong", "hong_xiong", "dian_xiong");
        put(map, Type.POISON, "shi_ying_she");
        // Realm 1 - hundred beast king
        put(map, Type.DEFENSE, "yan_xu_quan", "gangjiagui");
        put(map, Type.STRENGTH, "hu");
        put(map, Type.SPEED, "xunjiejinbao");
        put(map, Type.POISON, "ke_wen_she");
        // Realm 2 - thousand beast king
        put(map, Type.DEFENSE, "yao_ya_quan", "shangjianxuangui");
        put(map, Type.SPECIAL, "lei_dian_lang", "lianchenlu");
        put(map, Type.POISON, "su_hui_she");
        // Realm 3 - ten thousand beast king
        put(map, Type.STRENGTH, "yue_ao_yan_quan", "liaoyuanhuoxiong", "jinrenwanghu");
        put(map, Type.GROUP, "dilaoleiguantoulang");
        put(map, Type.SPECIAL, "lei_guan_tou_lang");
        // Realm 4 - beast emperor
        put(map, Type.DEFENSE, "shan_mai_di_yan_quan", "bumiexuanwu");
        put(map, Type.SPECIAL, "fengleidianlanghuang");
        put(map, Type.STRENGTH, "xiongshabaihu");
        put(map, Type.SPEED, "hhongtaofuhailing");
        // Other native beasts; do not change the existing profiles of the 32 raid candidates.
        put(map, Type.FLIGHT, FLYERS.toArray(String[]::new));
        put(map, Type.SPEED, ICE_SHARKS.toArray(String[]::new));
        put(map, Type.SPEED, "chuanyuqingbao", "zixiaojiebao", "ziyaojiexingbao", "hao_dian_lang",
                "huli_0", "huli_1", "huli_2", "huli_3", "huli_4", "huli_5",
                "lu", "rongwenlu", "liandingjielu", "qianlianguichenlu",
                "shuilingyang", "bishuiling", "yuanyuelin", "cangyuelingjun");
        put(map, Type.STRENGTH, "huoyanxiong", "lieyanxiong", "jinhuomoyanxiong", "jinfenghu");
        put(map, Type.DEFENSE, "yingkegui", "huishangao", "mumeishujing_1", "mumeishujing_2",
                "mumeishujing_3", "mumeishujing_4", "mumeishujing_5");
        put(map, Type.SPECIAL, "hunshou_1", "hunshou_2", "hunshou_3", "hunshou_4", "hunshou");
        put(map, Type.POISON, "zhou_shi_ling_ran", "shi_kong_zhen_yu_mang");
        // Exact tier-only IDs: squad ants, mission NPCs, special creatures and dungeon variants.
        // These retain their tags and native behavior; ecology is UNKNOWN except for the colony core.
        // The two jiang... cultivator IDs are legacy tag entries absent from the 10.4 registry snapshot.
        put(map, Type.GROUP, "gong_bing_yi", "jiang_jun_yi", "xing_jun_yi", COLONY_CORE);
        put(map, Type.STRENGTH, "bai_gu_che_lun", "gu_xiu", "jiang_shi_gu_xiu", "jiangshiguxiusizhuan",
                "maomin", "liaoyuanhuoxiongdilao");
        put(map, Type.POISON, "bai_xiang_xian_she", "xue_he_mang");
        put(map, Type.DEFENSE, "zhenbaoxuangui");
        return Map.copyOf(map);
    }

    private static void put(Map<String, Type> map, Type type, String... ids) {
        for (String id : ids) {
            if (map.put(id, type) != null) throw new IllegalStateException("Duplicate beast type: " + id);
        }
    }

    /** Exact or configured archetype. Unknown IDs retain the historical STRENGTH fallback. */
    public static Type type(String id) {
        Type exact = exactType(path(id));
        return exact == null ? Type.STRENGTH : exact;
    }

    public static boolean known(String id) {
        return exactType(path(id)) != null;
    }

    /** Intended environment; not proof of a usable navigator or a permit to replace native movement. */
    public static Medium medium(String id) {
        String key = path(id);
        if (key == null) return Medium.GROUND;
        if (FLYERS.contains(key)) return Medium.FLIGHT;
        return ICE_SHARKS.contains(key) ? Medium.WATER : Medium.GROUND;
    }

    /** Ecology is exact-only. A colony core avoids combat and is not a predator or a herbivore. */
    public static Instinct instinct(String id) {
        String key = path(id);
        if (COLONY_CORE.equals(key)) return Instinct.COLONY_CORE;
        if (HundredRealms.rank(id) < 0) return Instinct.UNKNOWN;
        return HERBIVORES.contains(key) ? Instinct.HERBIVORE : Instinct.PREDATOR;
    }

    /** Opt-in name hints, including vanilla and third-party IDs. A guess never grants raid or ecology eligibility. */
    public static Type inferType(String id) {
        Type exact = exactType(path(id));
        if (exact != null) return exact;
        if (id == null) return Type.STRENGTH;
        var identifier = HINT_ID.matcher(id);
        if (!identifier.matches()) return Type.STRENGTH;
        // Drop the namespace only for lexical hints, never for the exact table above.
        String key = identifier.group(1);
        if (key.contains("texiao") || key.contains("xuying") || key.contains("huanxiang")
                || key.contains("tanshewu") || key.contains("projectile") || key.contains("illusion")) return Type.STRENGTH;
        int separator = Math.max(Math.max(key.lastIndexOf('_'), key.lastIndexOf('/')), key.lastIndexOf('-'));
        Type hint = switch (key.substring(separator + 1)) {
            case "bat", "bird", "eagle", "hawk", "falcon", "owl", "crane", "vulture",
                 "ying", "sun", "diao", "xiao", "he", "fu" -> Type.FLIGHT;
            case "wolf", "fox", "ocelot", "leopard", "cheetah", "shark", "deer", "antelope", "sha" -> Type.SPEED;
            case "turtle", "tortoise", "armadillo", "golem" -> Type.DEFENSE;
            case "spider", "scorpion", "snake", "viper", "cobra", "she", "mang", "ran" -> Type.POISON;
            case "ant", "swarm", "yi" -> Type.GROUP;
            case "witch", "mage", "wizard", "necromancer", "sorcerer" -> Type.SPECIAL;
            default -> null;
        };
        if (hint != null) return hint;
        if (key.endsWith("lang") || key.endsWith("bao")) return Type.SPEED;
        if (key.endsWith("gui") || key.startsWith("mumeishujing_")) return Type.DEFENSE;
        return Type.STRENGTH;
    }

    private static String path(String id) {
        return id != null && id.startsWith("guzhenren:") ? id.substring("guzhenren:".length()) : id;
    }

    private static Type exactType(String key) {
        if (key == null) return null;
        Type override = OVERRIDES.get(key);
        return override == null ? TABLE.get(key) : override;
    }

    /** Parses a configured type name (enum name or Chinese label); null when unrecognised. */
    public static Type parse(String value) {
        if (value == null) return null;
        String v = value.trim();
        if (v.isEmpty()) return null;
        for (Type t : Type.values()) {
            if (t.name().equalsIgnoreCase(v) || t.cn.equals(v)) return t;
        }
        try {
            return Type.valueOf(v.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /**
     * Installs "entityId=TypeName" override lines. Invalid lines are returned so the caller can
     * report them instead of failing silently.
     */
    public static List<String> overrides(List<String> lines) {
        List<String> rejected = new ArrayList<>();
        OVERRIDES.clear();
        if (lines == null) return rejected;
        for (String raw : lines) {
            if (raw == null) continue;
            String line = raw.trim();
            if (line.isEmpty()) continue;
            int eq = line.indexOf('=');
            if (eq <= 0) {
                rejected.add(raw);
                continue;
            }
            String id = path(line.substring(0, eq).trim());
            Type type = parse(line.substring(eq + 1));
            if (id.isEmpty() || type == null) {
                rejected.add(raw);
                continue;
            }
            OVERRIDES.put(id, type);
        }
        return rejected;
    }

    public static Map<String, Type> overridesView() {
        return Map.copyOf(OVERRIDES);
    }

    public static List<String> poolTypes() {
        List<String> out = new ArrayList<>();
        for (Type t : Type.values()) out.add(t.cn);
        return out;
    }

    /** Trait IDs allowed for this archetype, as an immutable set. */
    public static Set<String> traitSet(Type type) {
        return Set.copyOf(type.traits());
    }

    public static Set<String> allTypeTraits() {
        Set<String> all = new java.util.HashSet<>();
        for (Type t : Type.values()) all.addAll(t.traits());
        return Set.copyOf(all);
    }
}
