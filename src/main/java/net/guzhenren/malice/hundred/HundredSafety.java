package net.guzhenren.malice.hundred;

import java.util.*;
import dev.xkmc.l2hostility.content.capability.mob.MobTraitCap;
import dev.xkmc.l2hostility.content.config.EntityConfig;
import dev.xkmc.l2hostility.content.config.WorldDifficultyConfig;
import dev.xkmc.l2hostility.init.registrate.LHTraits;
import dev.xkmc.l2core.capability.attachment.GeneralCapabilityHolder;
import dev.xkmc.l2hostility.init.registrate.LHMiscs;
import net.guzhenren.malice.GuzhenrenMalice;
import net.guzhenren.malice.GuzhenrenVersion;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.LivingEntity;

/** Candidate whitelist, NOT a claim of client combat certification. */
public final class HundredSafety {
    public static final String RAID="GuzhenrenHundredRaid", ROLE="GuzhenrenHundredRole", REALM="GuzhenrenHundredRealm",
            MINION="GuzhenrenHundredMinion", MINION_UNTIL="GuzhenrenHundredMinionUntil";
    public static final List<String> CANDIDATES=HundredRealms.pool(0);
    private HundredSafety() {}
    public static boolean marked(LivingEntity e) {return e.getPersistentData().hasUUID(RAID);}
    /** Zero-based realm, or -1 when the entity carries no realm marker (legacy role-based entity). */
    public static int realmOf(LivingEntity e) {
        return e.getPersistentData().contains(REALM)
                ? Math.max(0,Math.min(4,e.getPersistentData().getInt(REALM))) : -1;
    }
    /** Summoned helper: dies with its timer, and never counts toward the raid kill ledger. */
    public static boolean isMinion(LivingEntity e) {return e.getPersistentData().getBoolean(MINION);}
    public static String gate() {
        var version=GuzhenrenVersion.detect();
        if(version!=GuzhenrenVersion.V98&&version!=GuzhenrenVersion.V104&&version!=GuzhenrenVersion.V1122)
            return "百天模式仅支持已核对的蛊真人9.8、10.4或11.22宗门家族优化版";
        if(!HundredConfig.UNVALIDATED_TEST_POOL.get())return "候选池尚未完成客户端战斗/建筑验收。仅独立测试世界可设置 allowUnvalidatedPoolInTestWorld=true；正式安全池尚未放行";
        return null;
    }
    /** Re-reads beastTypeOverrides; invalid lines are reported instead of silently ignored. */
    public static void refreshTypeOverrides() {
        List<String> rejected=BeastTypes.overrides(List.copyOf(HundredConfig.BEAST_TYPE_OVERRIDES.get()));
        if(!rejected.isEmpty())GuzhenrenMalice.LOGGER.warn("[百天兽潮] 无法识别的战斗类型覆盖配置，已忽略: {}",rejected);
    }
    @SuppressWarnings("unchecked") public static GeneralCapabilityHolder<LivingEntity,MobTraitCap> holder() {
        return (GeneralCapabilityHolder<LivingEntity,MobTraitCap>)LHMiscs.MOB.type();
    }
    public static void prepare(LivingEntity e,MobTraitCap cap) {
        if(!marked(e))return;
        EntityConfig.Config old=cap.getConfigCache(e);
        int role=e.getPersistentData().getInt(ROLE);
        int realm=realmOf(e);
        boolean ranked=realm>=0;
        int level=ranked?realm:0;
        int base=ranked?HundredConfig.REALM_BASE_LEVELS[level].get():HundredConfig.roleBase(role);
        var difficulty=new WorldDifficultyConfig.DifficultyConfig(base,base,0,0,1,1,0);
        EntityConfig.Config c=new EntityConfig.Config(List.of(e.getType()),difficulty);
        c.healthScale=old==null?1.5:old.healthScale;
        c.attackScale=old==null?1.5:old.attackScale;
        c.maxLevel=HundredConfig.LEVEL_CAP.get();
        c.maxTraitCount=ranked?HundredConfig.REALM_TRAIT_CAPS[level].get():HundredConfig.roleTraitCap(role);
        // Allowed traits follow the beast's combat archetype, so two beasts of the same realm
        // do not receive an identical trait pool.
        String path=BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
        Set<String> safe=BeastTypes.traitSet(BeastTypes.type(path));
        // Config is private to this entity. Never mutate the merged datapack config.
        if(old!=null)c.trait(old.traits().stream().filter(t->safe.contains(t.trait().getRegistryName().toString())).limit(c.maxTraitCount).toList());
        for(var trait:LHTraits.TRAITS.get()) {
            if(!safe.contains(trait.getRegistryName().toString()))c.blacklist(trait);
        }
        // Actual 3.0.18 clears all preset results if this is true.
        c.presetTraitsOnly=false;
        cap.setConfigCache(c);
        cap.noDrop=true;
    }
    /** Every granted trait must belong to this entity's own archetype whitelist. */
    public static boolean traitsSafe(LivingEntity e,MobTraitCap cap) {
        if(cap.traits.isEmpty())return true;
        Set<String> safe=BeastTypes.traitSet(BeastTypes.type(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()));
        return cap.traits.keySet().stream().allMatch(t->safe.contains(t.getRegistryName().toString()));
    }
    /**
     * Entity-less variant: checks against the union of every archetype whitelist.
     *
     * <p>Kept for callers that only hold the capability (including older test fixtures).
     * It is looser than the per-entity check, so production paths must call
     * {@link #traitsSafe(LivingEntity, MobTraitCap)}.
     */
    public static boolean traitsSafe(MobTraitCap cap) {
        if(cap.traits.isEmpty())return true;
        Set<String> safe=BeastTypes.allTypeTraits();
        return cap.traits.keySet().stream().allMatch(t->safe.contains(t.getRegistryName().toString()));
    }

    // A callback inherits only its actual dying source, never a nearby/recent death.
    private record LootSite(net.minecraft.server.level.ServerLevel level,UUID entity,double x,double y,double z) {}
    private record LootScope(LivingEntity source,LootSite site) {}
    private static final ThreadLocal<LootScope> LOOT=new ThreadLocal<>();

    public static <T> T withLootSource(LivingEntity source,java.util.function.Supplier<T> action) {
        LootScope previous=LOOT.get();
        LOOT.set(new LootScope(source,null));
        try{return action.get();}finally{restoreLoot(previous);}
    }
    private static void restoreLoot(LootScope previous) {
        if(previous==null)LOOT.remove();else LOOT.set(previous);
    }
    private static LootSite lootSite() {
        LootScope scope=LOOT.get();if(scope==null)return null;
        if(scope.site()!=null)return scope.site();
        LivingEntity e=scope.source();
        if(e==null||!marked(e)||!e.isDeadOrDying()||!(e.level() instanceof net.minecraft.server.level.ServerLevel level))return null;
        return new LootSite(level,e.getUUID(),e.getX(),e.getY(),e.getZ());
    }
    /** Called exactly while a native task is registered inside its source death procedure. */
    public static Runnable wrapDeferredDrop(Runnable action) {
        LootSite site=lootSite();if(site==null)return action;
        return ()->{
            LootScope previous=LOOT.get();LOOT.set(new LootScope(null,site));
            try{action.run();}finally{restoreLoot(previous);}
        };
    }
    public static boolean suppressDrop(net.minecraft.server.level.ServerLevel level,net.minecraft.world.entity.Entity entity) {
        boolean orb=entity instanceof net.minecraft.world.entity.ExperienceOrb;
        if(!orb&&!(entity instanceof net.minecraft.world.entity.item.ItemEntity))return false;
        if(!orb&&((net.minecraft.world.entity.item.ItemEntity)entity).getOwner()!=null)return false;
        LootSite site=lootSite();
        return site!=null&&site.level()==level&&entity.distanceToSqr(site.x(),site.y(),site.z())<=9.0;
    }
}
