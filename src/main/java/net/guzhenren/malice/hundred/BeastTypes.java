package net.guzhenren.malice.hundred;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Combat archetypes for raid beasts. Pure Java on purpose: this class holds no Minecraft
 * types so the offline logic tests can cover it without a game classpath.
 *
 * <p>Every ID listed here is also present in {@link HundredRealms} catalogue and therefore
 * verified against the 9.8 registry. An unknown ID falls back to {@link Type#STRENGTH}; the
 * fallback is stated in the docs instead of being silently guessed per entity.
 */
public final class BeastTypes {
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
        put(map, Type.FLIGHT, "qiebaoxuanying");
        // Realm 4 - beast emperor
        put(map, Type.DEFENSE, "shan_mai_di_yan_quan", "bumiexuanwu");
        put(map, Type.SPECIAL, "fengleidianlanghuang");
        put(map, Type.STRENGTH, "xiongshabaihu");
        put(map, Type.SPEED, "hhongtaofuhailing");
        put(map, Type.FLIGHT, "ji_feng_lve_yun_diao");
        return Map.copyOf(map);
    }

    private static void put(Map<String, Type> map, Type type, String... ids) {
        for (String id : ids) {
            if (map.put(id, type) != null) throw new IllegalStateException("Duplicate beast type: " + id);
        }
    }

    /** Archetype for an entity path (no namespace). Unknown IDs fall back to STRENGTH. */
    public static Type type(String id) {
        if (id == null) return Type.STRENGTH;
        String key = id.startsWith("guzhenren:") ? id.substring("guzhenren:".length()) : id;
        Type override = OVERRIDES.get(key);
        if (override != null) return override;
        return TABLE.getOrDefault(key, Type.STRENGTH);
    }

    public static boolean known(String id) {
        if (id == null) return false;
        String key = id.startsWith("guzhenren:") ? id.substring("guzhenren:".length()) : id;
        return TABLE.containsKey(key) || OVERRIDES.containsKey(key);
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
            String id = line.substring(0, eq).trim();
            if (id.startsWith("guzhenren:")) id = id.substring("guzhenren:".length());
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
