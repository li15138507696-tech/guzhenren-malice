package net.guzhenren.malice.test;

import java.util.Set;
import java.util.UUID;
import net.guzhenren.malice.hundred.BeastTypes.Instinct;
import net.guzhenren.malice.hundred.BeastTypes.Medium;
import net.guzhenren.malice.hundred.HundredInstinctEcology;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Real-registry, disposable-mob fixture; never shipped in the production mod. */
@EventBusSubscriber(modid = "hundred_runtime_tests")
public final class HundredInstinctEcologyTests {
    private static final Set<String> FLIGHT_104 = Set.of(
            "biao", "qiliu_he", "lan_feng_sun", "anduodiao", "fengyun_he", "feng_huo_ying",
            "lingbohe", "lueshiying", "lie_gang_feng_ying", "yao_guang_feng_sun", "qiebaoxuanying",
            "xueyingxionghe", "ji_feng_lve_yun_diao", "shentouguiduoxiao", "yinyangshengsihe",
            "xuefu", "xuxuyifu", "daochixuefu", "xueyuxingfu", "lixuemofu", "yinyangshengsihedilao",
            "jiang_jun_yi", "wang_yi");
    private static final Set<String> WATER_104 = Set.of("bing_jiao_sha", "bing_lin_sha", "xuan_shuang_bing_sha",
            "han_yuan_bing_sha", "bing_po_long_wen_sha");
    private static final Set<String> EXTRA_PREDATORS = Set.of("gong_bing_yi", "xing_jun_yi", "jiang_jun_yi",
            "bai_xiang_xian_she", "xue_he_mang", "liaoyuanhuoxiongdilao", "yinyangshengsihedilao", "zhenbaoxuangui");

    private HundredInstinctEcologyTests() {}

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hundredinstinctecologytest").requires(s -> s.hasPermission(2))
                .executes(ctx -> {
                    run(ctx.getSource().getServer().overworld());
                    return 1;
                }));
    }

    public static void run(ServerLevel level) {
        for (String id : FLIGHT_104) check(HundredInstinctEcology.profile(nativeMob(level, id)).medium() == Medium.FLIGHT, id);
        for (String id : WATER_104) check(HundredInstinctEcology.profile(nativeMob(level, id)).medium() == Medium.WATER, id);
        for (String id : EXTRA_PREDATORS) check(HundredInstinctEcology.profile(nativeMob(level, id)).instinct() == Instinct.PREDATOR, id);
        check(HundredInstinctEcology.profile(nativeMob(level, "shuilingyang")).medium() == Medium.GROUND, "water antelope is not a shark");
        check(HundredInstinctEcology.profile(nativeMob(level, "wang_yi")).instinct() == Instinct.COLONY_CORE, "king ant colony core");
        var grey = HundredInstinctEcology.profile(nativeMob(level, "hui_lang"));
        check(HundredInstinctEcology.sameFamily(grey, HundredInstinctEcology.profile(nativeMob(level,"fengleidianlanghuang"))),
                "grey wolf allies with lightning wolf emperor");
        check(HundredInstinctEcology.sameFamily(grey, HundredInstinctEcology.profile(nativeMob(level,"dilaoleiguantoulang"))),
                "dungeon wolf retains native family without tag membership");
        check(!HundredInstinctEcology.sameFamily(grey, HundredInstinctEcology.profile(nativeMob(level,"hui_xiong"))),
                "old plural lang tag does not add Bears");
        check(!HundredInstinctEcology.sameFamily(grey, HundredInstinctEcology.profile(EntityType.WOLF.create(level))),
                "vanilla wolf does not join native packs");
        check(HundredInstinctEcology.eligible(nativeMob(level,"hui_lang")), "native tiered pathfinder admitted");
        check(!HundredInstinctEcology.eligible(nativeMob(level,"tieguanyingxuying")), "untiered native illusion not admitted");
        check(HundredInstinctEcology.protectedEntity(nativeMob(level,"tieguanyingxuying")), "texiao tag overrides bird family");
        var guXiu = ResourceLocation.fromNamespaceAndPath("guzhenren", "gu_xiu");
        if (BuiltInRegistries.ENTITY_TYPE.containsKey(guXiu)) {
            check(HundredInstinctEcology.protectedEntity(nativeMob(level,"gu_xiu")), "Malice EXCLUDE wins over tier");
        }
        check(HundredInstinctEcology.protectedEntity(nativeMob(level,"maomin")), "tier-only mission unit retains native behavior");
        check(HundredInstinctEcology.protectedEntity(nativeMob(level,"xuanxiziliuzhuan")), "natural final boss excluded too");

        for (EntityType<? extends Mob> type : Set.of(EntityType.WOLF, EntityType.POLAR_BEAR, EntityType.SPIDER,
                EntityType.FOX, EntityType.OCELOT, EntityType.HOGLIN, EntityType.ZOMBIE, EntityType.PILLAGER, EntityType.EVOKER)) {
            check(HundredInstinctEcology.eligible(type.create(level)), "eligible vanilla mob " + type);
        }
        for (EntityType<? extends Mob> type : Set.of(EntityType.VILLAGER, EntityType.IRON_GOLEM, EntityType.COW, EntityType.PIG, EntityType.SHEEP,
                EntityType.CHICKEN, EntityType.ENDER_DRAGON, EntityType.WITHER, EntityType.WARDEN)) {
            check(!HundredInstinctEcology.eligible(type.create(level)), "ineligible vanilla mob " + type);
        }

        TamableAnimal wolf = EntityType.WOLF.create(level);
        check(!HundredInstinctEcology.protectedEntity(wolf), "unclaimed wolf can use native behavior AI");
        wolf.setOwnerUUID(UUID.randomUUID());
        check(HundredInstinctEcology.protectedEntity(wolf), "offline owner protects before tame bit changes");
        wolf.setOwnerUUID(null); wolf.setTame(true, false);
        check(HundredInstinctEcology.protectedEntity(wolf), "tame bit protects without owner UUID");
        wolf.setTame(false, false);
        var passenger = EntityType.PARROT.create(level);
        check(passenger.startRiding(wolf, true) && HundredInstinctEcology.protectedEntity(wolf), "vehicle is protected");
        passenger.stopRiding();
        var wait = BuiltInRegistries.MOB_EFFECT.getHolder(ResourceKey.create(Registries.MOB_EFFECT,
                ResourceLocation.fromNamespaceAndPath("guzhenren", "yuan_di_dai_mian"))).orElseThrow();
        wolf.addEffect(new MobEffectInstance(wait, 20));
        check(HundredInstinctEcology.protectedEntity(wolf), "wait status protects entered after attachment");
        wolf.removeEffect(wait);
        check(!HundredInstinctEcology.protectedEntity(wolf), "wait removal restores eligibility");
        checkOptionalApis(wolf);
        System.out.println("HUNDRED_INSTINCT_ECOLOGY TEST PASS");
    }

    private static void checkOptionalApis(Mob mob) {
        try {
            var rts = Class.forName("com.guzhenrenlibrary.rts.server.RtsOrderManager", false,
                    HundredInstinctEcologyTests.class.getClassLoader());
            var clear = rts.getMethod("clear", UUID.class);
            try {
                rts.getMethod("orderMove", Mob.class, double.class, double.class, double.class, UUID.class)
                        .invoke(null, mob, mob.getX() + 20, mob.getY(), mob.getZ() + 20, UUID.randomUUID());
                check(HundredInstinctEcology.protectedEntity(mob), "unowned mob with active order is protected");
            } finally {
                clear.invoke(null, mob.getUUID());
            }
            check(!HundredInstinctEcology.protectedEntity(mob), "cleared order is not protected");
        } catch (ClassNotFoundException absent) {
            check(!HundredInstinctEcology.protectedEntity(mob), "missing RTS class does not block ordinary mobs");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("RTS fixture could not run", error);
        }
        try {
            var traits = Class.forName("com.guzhenrenlibrary.trait.TraitStats", false,
                    HundredInstinctEcologyTests.class.getClassLoader());
            var existing = (java.util.List<?>) traits.getMethod("traitIdsOf", LivingEntity.class).invoke(null, mob);
            check(Set.copyOf(existing).equals(HundredInstinctEcology.traits(mob)), "read-only trait mirror");
        } catch (ClassNotFoundException absent) {
            check(HundredInstinctEcology.traits(mob).isEmpty(), "missing trait class returns empty set");
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Trait fixture could not run", error);
        }
    }

    private static Mob nativeMob(ServerLevel level, String path) {
        var id = ResourceLocation.fromNamespaceAndPath("guzhenren", path);
        check(BuiltInRegistries.ENTITY_TYPE.containsKey(id), "actual native registry entry " + path);
        var entity = BuiltInRegistries.ENTITY_TYPE.get(id).create(level);
        if (entity instanceof Mob mob) return mob;
        throw new AssertionError("expected Mob for " + path + ", found " + entity);
    }

    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
    }
}
