package net.guzhenren.malice.hundred;

import java.util.*;
import java.util.function.*;
import net.guzhenren.malice.GuzhenrenMalice;
import net.guzhenren.network.GuzhenrenModVariables;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.entity.*;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Scope only the actual 9.8 mode boss; natural/story NPCs retain their native behavior. */
public final class HundredFinalBoss {
    public static final String ID="xuanxiziliuzhuan", NAME="百天终局 · 玄息子(六转)";
    public static final String BOSS="GuzhenrenHundredFinalBoss", CHILD="GuzhenrenHundredBossChild",
            CHILD_RAID="GuzhenrenHundredChildRaid", EFFECTS="GuzhenrenHundredBossEffects";
    private static final Set<String> CHILD_TYPES=Set.of("duo_zhong_jian_ying_1","qiu_4","feishazoushishiti","sungushititexiao",
            "mingsishajietexiao","qidaohuotexiao_51","qidaojinqitexiao_51","qidaoshaqitexiao_51",
            "qidaoshaqitexiaoshazhao","qidaoxueqitexiao_51","qitunliuhetexiao","qidaosiqitexiao_51");
    public record Scope(Mob boss,UUID raid,boolean initializing) {}
    private static final ThreadLocal<Scope> CURRENT=new ThreadLocal<>();
    private static final Map<MinecraftServer,Runtime> RUNTIME=new IdentityHashMap<>();
    private static final class Runtime {
        final HundredBossQueue<Scope> queue=new HundredBossQueue<>(4096,16,1280);
        final Map<UUID,Entity> children=new HashMap<>();
        final Set<LivingEntity> affected=Collections.newSetFromMap(new WeakHashMap<>());
        int rejected;
    }
    private HundredFinalBoss(){}
    private static Runtime runtime(MinecraftServer s){return RUNTIME.computeIfAbsent(s,k->new Runtime());}
    public static boolean isBoss(Entity e){
        return e instanceof Mob && e.getPersistentData().getBoolean(BOSS)
            &&e.getPersistentData().hasUUID(HundredSafety.RAID)
            &&BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).equals(ResourceLocation.fromNamespaceAndPath("guzhenren",ID));
    }
    public static Scope scope(){return CURRENT.get();}
    public static boolean scoped(){return scope()!=null;}
    public static boolean valid(Scope c){
        if(c==null||c.boss.getServer()==null||c.boss.isRemoved()||!c.boss.isAlive())return false;
        var s=HundredState.get(c.boss.getServer());
        return s.clock.status()==HundredClock.Status.RUNNING&&s.finalRaid&&s.raid.equals(c.raid)
                &&s.current(c.boss.getUUID())&&s.dimension.equals(c.boss.level().dimension().location().toString());
    }
    public static Scope of(Entity e) {
        if(e==null||e.level().isClientSide())return null;
        if(isBoss(e))return new Scope((Mob)e,e.getPersistentData().getUUID(HundredSafety.RAID),false);
        var t=e.getPersistentData();
        if(t.hasUUID(CHILD)&&e.level() instanceof ServerLevel l){
            var parent=l.getEntity(t.getUUID(CHILD));
            if(isBoss(parent)&&t.hasUUID(CHILD_RAID))return new Scope((Mob)parent,t.getUUID(CHILD_RAID),false);
        }
        return null;
    }
    public static void run(Scope c,Runnable action){
        if(c==null){action.run();return;}
        if(!valid(c))return;
        Scope previous=CURRENT.get();CURRENT.set(c);
        try{action.run();}finally{if(previous==null)CURRENT.remove();else CURRENT.set(previous);}
    }
    public static boolean call(Scope c,BooleanSupplier action){
        boolean[] result={false};run(c,()->result[0]=action.getAsBoolean());return result[0];
    }
    /** Player death, drops, graves and reactive abilities keep the server's existing rules. */
    public static boolean playerCall(BooleanSupplier action){
        Scope previous=CURRENT.get();CURRENT.remove();
        try{return action.getAsBoolean();}finally{if(previous!=null)CURRENT.set(previous);}
    }
    /** Cached copy of the config flag; refreshed on server start so the hot path is a field read. */
    public static volatile boolean FAST_GATE=true;
    public static void refreshGate(){FAST_GATE=HundredConfig.GLOBAL_MIXIN_GATE.get();}
    public static void tickEntity(Entity e){
        // Hot path: an entity that never carried a hundred-mode marker skips all mode logic.
        // This runs for every entity tick on the server, so it must stay a couple of NBT reads.
        if(FAST_GATE) {
            var tag=e.getPersistentData();
            if(!tag.getBoolean(BOSS)&&!tag.hasUUID(CHILD)){e.tick();return;}
        }
        Scope c=of(e);
        if(e.getPersistentData().hasUUID(CHILD)&&!valid(c)){e.discard();return;}
        if(c!=null){if(!valid(c)){e.discard();return;}run(c,e::tick);}else e.tick();
    }
    public static boolean allowed(Scope c,Entity e){
        if(c==null)return true;
        if(c.initializing)return false; // Native nearby-entity loop mixes story and arbitrary last-entity HP.
        if(e==c.boss)return true;
        if(Hundred1122.owner(e)==c.boss)return true;
        if(e.getPersistentData().hasUUID(CHILD)&&e.getPersistentData().getUUID(CHILD).equals(c.boss.getUUID()))return true;
        return e instanceof ServerPlayer p&&valid(c)&&HundredController.isParticipant(p,HundredState.get(c.boss.getServer()));
    }
    public static List<Entity> filter(List<Entity> list){
        Scope c=scope();return c==null?list:list.stream().filter(e->allowed(c,e)).toList();
    }
    /** The native global queue is unchanged for every other entity. */
    public static boolean enqueue(int delay,Runnable action){
        Scope c=scope();if(c==null)return false;
        if(!c.initializing&&valid(c)){
            var r=runtime(c.boss.getServer());
            if(!r.queue.add(c,c.boss.getServer().getTickCount(),delay,action)&&++r.rejected==1)
                GuzhenrenMalice.LOGGER.warn("[百天玄息子] 已限制原生延迟队列：4096项/每刻16项/延迟1280刻");
        }
        return true;
    }
    public static int pending(MinecraftServer server){return runtime(server).queue.size();}
    public static int children(MinecraftServer server){return runtime(server).children.size();}
    public static void maintain(MinecraftServer server,boolean advance){
        var r=runtime(server);
        for(var it=r.children.values().iterator();it.hasNext();){
            Entity child=it.next();
            if(child.isRemoved()){it.remove();continue;}
            if(!valid(of(child))||child.level().getGameTime()>child.getPersistentData().getLong("GuzhenrenHundredChildExpiry")){child.discard();it.remove();}
        }
        for(LivingEntity e:new ArrayList<>(r.affected)){
            if(e.isRemoved()){r.affected.remove(e);continue;}
            cleanEffects(e);
            if(e.getPersistentData().getCompound(EFFECTS).isEmpty())r.affected.remove(e);
        }
        r.queue.tick(advance?server.getTickCount():Long.MIN_VALUE,HundredFinalBoss::valid,HundredFinalBoss::run);
    }
    private static String effectKey(Holder<MobEffect> effect){return BuiltInRegistries.MOB_EFFECT.getKey(effect.value()).toString();}
    public static Scope effectScope(LivingEntity e,Holder<MobEffect> effect){
        CompoundTag tag=e.getPersistentData().getCompound(EFFECTS).getCompound(effectKey(effect));
        if(!tag.hasUUID("boss")||!tag.hasUUID("raid")||e.getServer()==null)return null;
        var dim=ResourceLocation.tryParse(tag.getString("dimension"));if(dim==null)return null;
        ServerLevel level=e.getServer().getLevel(ResourceKey.create(Registries.DIMENSION,dim));
        Entity boss=level==null?null:level.getEntity(tag.getUUID("boss"));
        return isBoss(boss)?new Scope((Mob)boss,tag.getUUID("raid"),false):null;
    }
    public static boolean ownsEffect(LivingEntity e,Holder<MobEffect> effect){
        return e.getPersistentData().getCompound(EFFECTS).contains(effectKey(effect));
    }
    public static boolean mayAddEffect(LivingEntity e,MobEffectInstance effect){
        Scope c=scope();if(c==null)return true;
        if(e!=c.boss&&!allowed(c,e))return false;
        return !e.hasEffect(effect.getEffect())||ownsEffect(e,effect.getEffect());
    }
    public static void effectAdded(LivingEntity e,MobEffectInstance effect,boolean changed){
        if(!changed||e.level().isClientSide())return;
        String key=effectKey(effect.getEffect());CompoundTag all=e.getPersistentData().getCompound(EFFECTS);
        Scope c=scope();
        if(c==null){all.remove(key);return;}
        CompoundTag t=new CompoundTag();t.putUUID("boss",c.boss.getUUID());t.putUUID("raid",c.raid);
        t.putString("dimension",c.boss.level().dimension().location().toString());all.put(key,t);
        e.getPersistentData().put(EFFECTS,all);runtime(e.getServer()).affected.add(e);
    }
    public static boolean tickEffect(MobEffectInstance effect,LivingEntity e,Runnable changed){
        if(!ownsEffect(e,effect.getEffect()))return effect.tick(e,changed);
        Scope c=effectScope(e,effect.getEffect());
        if(!valid(c)||(e!=c.boss&&!allowed(c,e)))return false;
        return call(c,()->effect.tick(e,changed));
    }
    public static void cleanEffects(LivingEntity e){
        CompoundTag all=e.getPersistentData().getCompound(EFFECTS);
        for(String key:new ArrayList<>(all.getAllKeys())){
            var id=ResourceLocation.tryParse(key);
            var effect=id==null?Optional.<Holder.Reference<MobEffect>>empty():BuiltInRegistries.MOB_EFFECT.getHolder(id);
            if(effect.isEmpty()){all.remove(key);continue;}
            Scope c=effectScope(e,effect.get());
            if(!valid(c)||(e!=c.boss&&!allowed(c,e))){e.removeEffect(effect.get());all.remove(key);}
        }
    }
    public static void applyNativeHealth(Mob boss,ServerPlayer target){
        var vars=boss.getData(GuzhenrenModVariables.PLAYER_VARIABLES);
        boolean advanced=target.getData(GuzhenrenModVariables.PLAYER_VARIABLES).qianshuiyuan>=3;
        boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue((advanced?1150000:1750000)+boss.getRandom().nextInt(100001));
        vars.dahen_qidao=advanced?2500:3500;vars.markSyncDirty();boss.setHealth(boss.getMaxHealth());
        boss.getPersistentData().putBoolean("GuzhenrenHundredAdvancedTarget",advanced);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void join(EntityJoinLevelEvent event){
        if(event.getLevel().isClientSide())return;
        Entity e=event.getEntity();Scope c=scope();
        if(e.getPersistentData().hasUUID(CHILD))c=of(e);
        else if(c!=null&&!isBoss(e)){
            var id=BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());var r=runtime(c.boss.getServer());
            // Only verified spell types belong to this mode. In particular, never cancel player drops.
            if(!id.getNamespace().equals("guzhenren")||!CHILD_TYPES.contains(id.getPath())){
                if(Hundred1122.enabled()&&!(e instanceof net.minecraft.world.entity.item.ItemEntity)
                        &&!(e instanceof ExperienceOrb)&&!(e instanceof ServerPlayer)){
                    e.discard();event.setCanceled(true);
                }
                return;
            }
            if(e instanceof net.minecraft.world.entity.projectile.Projectile projectile
                    &&projectile.getOwner()!=null){
                Entity owner=Hundred1122.owner(projectile.getOwner());
                if(owner!=c.boss)return;
                if(owner!=projectile.getOwner())projectile.setOwner(owner);
            }
            if(r.children.size()>=128
                    ||!event.getLevel().hasChunkAt(e.blockPosition())){
                e.discard();event.setCanceled(true);return;
            }
            e.getPersistentData().putUUID(CHILD,c.boss.getUUID());e.getPersistentData().putUUID(CHILD_RAID,c.raid);
            e.getPersistentData().putLong("GuzhenrenHundredChildExpiry",e.level().getGameTime()+1280);
        }
        if(e.getPersistentData().hasUUID(CHILD)){
            if(!valid(c)){e.discard();event.setCanceled(true);return;}
            runtime(e.getServer()).children.put(e.getUUID(),e);
        }
        if(e instanceof LivingEntity living&&!isBoss(e)&&!e.getPersistentData().getCompound(EFFECTS).isEmpty()){
            runtime(e.getServer()).affected.add(living);cleanEffects(living);
        }
    }
    @SubscribeEvent public static void explosion(ExplosionEvent.Start event){if(scoped())event.setCanceled(true);}
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void damage(LivingIncomingDamageEvent event){
        Scope c=scope();if(c==null)c=of(event.getSource().getEntity());
        if(c!=null&&event.getEntity()!=c.boss&&(!valid(c)||!allowed(c,event.getEntity())))event.setCanceled(true);
    }
    @SubscribeEvent public static void target(LivingChangeTargetEvent event){
        if(isBoss(event.getEntity())&&event.getNewAboutToBeSetTarget()!=null
                &&!allowed(of(event.getEntity()),event.getNewAboutToBeSetTarget()))event.setCanceled(true);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent e){RUNTIME.remove(e.getServer());CURRENT.remove();}
}
