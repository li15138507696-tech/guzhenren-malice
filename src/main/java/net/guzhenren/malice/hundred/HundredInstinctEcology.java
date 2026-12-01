package net.guzhenren.malice.hundred;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.guzhenren.malice.GuzhenrenMalice;
import net.guzhenren.malice.MaliceTags;
import net.guzhenren.malice.hundred.BeastTypes.Instinct;
import net.guzhenren.malice.hundred.BeastTypes.Medium;
import net.guzhenren.malice.hundred.BeastTypes.Type;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ai.navigation.FlyingPathNavigation;
import net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;

/** Registry and compatibility policy for the optional instinct Goals; never changes an entity. */
public final class HundredInstinctEcology {
    private static final String NATIVE = "guzhenren";
    private static final TagKey<EntityType<?>> EFFECT_ENTITY = tag("texiao");
    private static final TagKey<EntityType<?>> HUMAN_ENTITY = tag("renzu");
    private static final ResourceLocation WAITING_EFFECT = nativeId("yuan_di_dai_mian");
    private static final ResourceLocation XUANXIZI = nativeId(HundredFinalBoss.ID);
    private static final Set<EntityType<?>> VANILLA_BEASTS = Set.of(EntityType.WOLF, EntityType.POLAR_BEAR,
            EntityType.SPIDER, EntityType.FOX, EntityType.OCELOT, EntityType.HOGLIN);

    public enum Family {
        WOLF("lang"), DOG("quan"), BEAR("xiong"), TIGER("hu"), LEOPARD("bao"), FOX("huli"),
        SNAKE("she"), TURTLE("gui"), DEER("lu"), ANTELOPE("ling"), BIRD("niao"), BAT("fu"),
        FISH("yu"), SOUL(null), WOOD(null), ANT(null), SPIDER(null), CAT(null), BOAR(null), OTHER(null);

        private final TagKey<EntityType<?>> tag;
        Family(String tagPath) { tag = tagPath == null ? null : HundredInstinctEcology.tag(tagPath); }
    }

    public record Profile(String id, Type type, Medium medium, Instinct instinct, Family family) {}

    private static final Family[] FAMILIES = Family.values();
    // These variant families and slotless native groups have no corresponding current entity tag entry.
    private static final Map<String, Family> UNTAGGED_FAMILIES = Map.ofEntries(
            Map.entry("dilaoleiguantoulang", Family.WOLF), Map.entry("huli_0", Family.FOX),
            Map.entry("liaoyuanhuoxiongdilao", Family.BEAR), Map.entry("yinyangshengsihedilao", Family.BIRD),
            Map.entry("bai_xiang_xian_she", Family.SNAKE), Map.entry("xue_he_mang", Family.SNAKE),
            Map.entry("zhenbaoxuangui", Family.TURTLE),
            Map.entry("hunshou", Family.SOUL), Map.entry("hunshou_1", Family.SOUL),
            Map.entry("hunshou_2", Family.SOUL), Map.entry("hunshou_3", Family.SOUL), Map.entry("hunshou_4", Family.SOUL),
            Map.entry("mumeishujing_1", Family.WOOD), Map.entry("mumeishujing_2", Family.WOOD),
            Map.entry("mumeishujing_3", Family.WOOD), Map.entry("mumeishujing_4", Family.WOOD),
            Map.entry("mumeishujing_5", Family.WOOD),
            Map.entry("gong_bing_yi", Family.ANT), Map.entry("xing_jun_yi", Family.ANT),
            Map.entry("jiang_jun_yi", Family.ANT), Map.entry("wang_yi", Family.ANT));
    // The frozen 10.4 entity classes for these extra tier entries use native flying navigation.
    // Keep the existing combat archetypes and 91-beast rules independent of navigation.
    private static final Set<String> FLYING_ANTS = Set.of("jiang_jun_yi", "wang_yi");
    // Real animals outside the 91-beast reference catalogue, present in the original tier tags.
    private static final Set<String> EXTRA_PREDATORS = Set.of("gong_bing_yi", "xing_jun_yi", "jiang_jun_yi",
            "bai_xiang_xian_she", "xue_he_mang", "liaoyuanhuoxiongdilao", "yinyangshengsihedilao", "zhenbaoxuangui");

    private HundredInstinctEcology() {}

    /** Static admission for the wild branch. Raid markers/config and dynamic exemptions belong to the caller. */
    public static boolean eligible(Mob mob) {
        if (!(mob instanceof PathfinderMob) || mob instanceof AbstractVillager || mob instanceof IronGolem) return false;
        EntityType<?> type = mob.getType();
        if (type == EntityType.WITHER || type == EntityType.ENDER_DRAGON || type == EntityType.WARDEN) return false;
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        // The native mod adds many beasts to minecraft:illager; never use that tag as admission.
        if (NATIVE.equals(id.getNamespace())) return MaliceTags.isTiered(type);
        // Non-hostile livestock aren't Enemy and are not in this narrow vanilla exception list.
        return mob instanceof Enemy || VANILLA_BEASTS.contains(type);
    }

    /** Juvenile protection applies to known beasts, not arbitrary hostile mobs. */
    public static boolean protectedJuvenile(Mob mob) {
        return mob.isBaby() && (NATIVE.equals(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace())
                || VANILLA_BEASTS.contains(mob.getType()));
    }

    /** Check at start, continuation, and before acting. Ownership can change without an entity reload. */
    public static boolean protectedEntity(Mob mob) {
        if (mob == null || mob.isVehicle() || mob instanceof OwnableEntity own && own.getOwnerUUID() != null
                || mob instanceof TamableAnimal animal && animal.isTame()) return true;
        var type = mob.getType();
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        if (type.is(MaliceTags.EXCLUDE) || type.is(EFFECT_ENTITY) || type.is(HUMAN_ENTITY)
                || XUANXIZI.equals(id)) return true;
        // Legacy tier tags include cultivators, mission units and artifacts. Without verified ecology
        // leave their native Goals alone rather than holding their move selector forever in IDLE.
        if (NATIVE.equals(id.getNamespace()) && MaliceTags.isTiered(type) && nativeInstinct(id) == Instinct.UNKNOWN) return true;
        for (var instance : mob.getActiveEffects()) {
            if (instance.getEffect().is(WAITING_EFFECT)) return true;
        }
        return OptionalLibrary.blocks(OptionalLibrary.NPC, mob, Boolean.TRUE)
                || OptionalLibrary.blocks(OptionalLibrary.ORDER, mob.getUUID(), null);
    }

    public static Profile profile(Mob mob) {
        var type = mob.getType();
        var registryId = BuiltInRegistries.ENTITY_TYPE.getKey(type);
        String id = registryId.toString();
        if (NATIVE.equals(registryId.getNamespace())) {
            var medium = FLYING_ANTS.contains(registryId.getPath()) ? Medium.FLIGHT : BeastTypes.medium(id);
            return new Profile(id, BeastTypes.type(id), medium, nativeInstinct(registryId),
                    nativeFamily(type, registryId.getPath()));
        }
        var nav = mob.getNavigation();
        var medium = nav instanceof FlyingPathNavigation ? Medium.FLIGHT
                : nav instanceof WaterBoundPathNavigation ? Medium.WATER : Medium.GROUND;
        return new Profile(id, BeastTypes.inferType(id), medium, Instinct.PREDATOR, vanillaFamily(type));
    }

    /** No accidental cross-mod packs, and unrelated OTHER species do not count as kin. */
    public static boolean sameFamily(Profile a, Profile b) {
        if (a.id().equals(b.id())) return true;
        return a.family() != Family.OTHER && a.family() == b.family()
                && namespace(a.id()).equals(namespace(b.id()));
    }

    /** Read existing library traits without mutating, assigning or depending on the optional library. */
    public static Set<String> traits(Mob mob) {
        if (mob == null || OptionalLibrary.TRAITS == null) return Set.of();
        try {
            Object raw = OptionalLibrary.TRAITS.invoke(null, mob);
            if (!(raw instanceof List<?> known) || known.isEmpty()) return Set.of();
            Set<String> result = new HashSet<>();
            for (Object key : known) if (key instanceof String value && !value.isBlank()) result.add(value);
            return Set.copyOf(result);
        } catch (ReflectiveOperationException | LinkageError ignored) {
            return Set.of();
        }
    }

    private static Family nativeFamily(EntityType<?> type, String path) {
        for (Family family : FAMILIES) if (family.tag != null && type.is(family.tag)) return family;
        return UNTAGGED_FAMILIES.getOrDefault(path, Family.OTHER);
    }

    private static Instinct nativeInstinct(ResourceLocation id) {
        return EXTRA_PREDATORS.contains(id.getPath()) ? Instinct.PREDATOR : BeastTypes.instinct(id.getPath());
    }

    private static Family vanillaFamily(EntityType<?> type) {
        if (type == EntityType.WOLF) return Family.WOLF;
        if (type == EntityType.POLAR_BEAR) return Family.BEAR;
        if (type == EntityType.FOX) return Family.FOX;
        if (type == EntityType.OCELOT) return Family.CAT;
        if (type == EntityType.SPIDER || type == EntityType.CAVE_SPIDER) return Family.SPIDER;
        if (type == EntityType.HOGLIN || type == EntityType.ZOGLIN) return Family.BOAR;
        return Family.OTHER;
    }

    private static String namespace(String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? "" : id.substring(0, colon);
    }

    private static ResourceLocation nativeId(String path) { return ResourceLocation.fromNamespaceAndPath(NATIVE, path); }
    private static TagKey<EntityType<?>> tag(String path) { return TagKey.create(Registries.ENTITY_TYPE, nativeId(path)); }

    /**
     * The 10.4 inner JAR has the effect/registry but no wrapper APIs. Resolve only the published
     * signatures observed in the native library wrapper, lazily via the mod classloader (as the
     * existing 11.22 bridge does). Older installs with no wrapper remain fully loadable.
     */
    private static final class OptionalLibrary {
        private static final Method NPC = hook("npc.NpcFilter", "isNpc", Entity.class, "boolean");
        private static final Method ORDER = hook("rts.server.RtsOrderManager", "get", UUID.class,
                "com.guzhenrenlibrary.rts.server.UnitOrder");
        private static final Method TRAITS = hook("trait.TraitStats", "traitIdsOf", LivingEntity.class, "java.util.List");

        private static Method hook(String owner, String name, Class<?> parameter, String result) {
            try {
                Class<?> api = Class.forName("com.guzhenrenlibrary." + owner, false,
                        HundredInstinctEcology.class.getClassLoader());
                Method method = api.getMethod(name, parameter);
                if (Modifier.isStatic(method.getModifiers()) && method.getReturnType().getName().equals(result)) return method;
                throw new NoSuchMethodException(name + " return descriptor");
            } catch (ClassNotFoundException absent) {
                return null; // Expected on 9.8; not a failure.
            } catch (ReflectiveOperationException | LinkageError | SecurityException mismatch) {
                GuzhenrenMalice.LOGGER.warn("[百天兽性] 可选本体接口不可用: {}#{}", owner, name, mismatch);
                return null;
            }
        }

        private static boolean blocks(Method hook, Object entityOrId, Boolean booleanResult) {
            if (hook == null) return false;
            try {
                Object result = hook.invoke(null, entityOrId);
                return booleanResult == null ? result != null : booleanResult.equals(result);
            } catch (ReflectiveOperationException | LinkageError ignored) {
                return true; // A present but failing protection API must not steal orders or drive an NPC.
            }
        }
    }
}
