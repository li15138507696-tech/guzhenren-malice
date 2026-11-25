package net.guzhenren.malice.test;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.hundred.*;
import net.guzhenren.network.GuzhenrenModVariables;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

public final class HundredBossTests {
    private static int passed;
    public static final Set<String> observedChildren=new HashSet<>();
    private static Runnable release=()->{};
    private static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("HUNDRED_BOSS PASS "+(++passed)+" "+name);}
    public static void run(MinecraftServer server) throws Exception {
        passed=0;observedChildren.clear();
        var level=server.overworld();
        var p=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BossFixture"));
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var cf=net.minecraft.network.Connection.class.getDeclaredField("channel");cf.setAccessible(true);cf.set(p.connection.getConnection(),channel);
        p.setGameMode(GameType.SURVIVAL);p.moveTo(0,-60,0,0,0);p.setInvulnerable(true);
        var f=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");f.setAccessible(true);
        @SuppressWarnings("unchecked") var players=(List<ServerPlayer>)f.get(server.getPlayerList());
        players.add(p);level.addNewPlayer(p);
        release=()->{HundredController.command(server,"stop",0);players.remove(p);level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);channel.finishAndReleaseAll();};
        HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
        var s=HundredState.get(server);s.clock.setDay(100);
        var warn=HundredController.class.getDeclaredMethod("warn",MinecraftServer.class,HundredState.class,boolean.class,long.class);warn.setAccessible(true);
        warn.invoke(null,server,s,true,HundredRules.FINAL_TICK);s.warningTicks=0;
        check(s.finalBossExpected&&s.totalPlanned==s.realmPlan.length&&s.bossPlanned==1,"new final warning reserves one separate NPC boss slot outside the beast ledger");
        poll(server,p,0,new HashSet<>());
    }
    private static void poll(MinecraftServer server,ServerPlayer p,int elapsed,Set<UUID> seen){
        HundredRuntimeTests.after(20,()->{
            try{
                var s=HundredState.get(server);
                for(UUID id:new ArrayList<>(s.entities.keySet())){
                    var e=p.serverLevel().getEntity(id);
                    if(e instanceof Mob m&&!HundredFinalBoss.isBoss(m)){
                        seen.add(id);
                        // Native dodge/guard may reject the first hit; do not abandon a living beast.
                        if(m.isAlive())m.hurt(p.damageSources().genericKill(),Float.MAX_VALUE);
                    }
                }
                if(s.finalBossSpawned){
                    var boss=(Mob)p.serverLevel().getEntity(s.finalBossId);
                    check(seen.size()==s.realmPlan.length&&s.killed==s.realmPlan.length,"all native beasts cleared before NPC boss");
                    check(s.clock.status()==HundredClock.Status.RUNNING&&s.wave==2,"challenge does not complete on beast deaths");
                    exercise(server,p,boss);return;
                }
                if(elapsed>=1200)throw new AssertionError("boss stage timeout status="+s.clock.status()+" phase="+s.phase+" wave="+s.wave+" killed="+s.killed+"/"+s.totalPlanned+" live="+s.liveInRaid()+" result="+s.lastResult);
                poll(server,p,elapsed+20,seen);
            }catch(Throwable ex){fail(ex);}
        });
    }
    private static void exercise(MinecraftServer server,ServerPlayer p,Mob boss) throws Exception {
        var l=p.serverLevel();var s=HundredState.get(server);
        check(HundredFinalBoss.isBoss(boss)&&!boss.getPersistentData().contains(HundredSafety.REALM),"real six-rank NPC is not a beast emperor");
        var vars=boss.getData(GuzhenrenModVariables.PLAYER_VARIABLES);
        check(vars.zhuanshu==6&&vars.jieduan==1&&vars.zuida_hunpo==70000,"actual native rank-six initialization");
        check(vars.dahen_qidao==3500,"HP/path-mark branch follows selected target, not ambient entities");
        check(boss.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).getBaseValue()>=1750000,"native requested HP range retained; effective cap is separate");
        var cap=HundredSafety.holder().getExisting(boss).orElseThrow();
        check(cap.isInitialized()&&cap.getLevel()>0&&cap.getLevel()<=300&&HundredSafety.traitsSafe(cap),"private safe L2 initialized once and capped");
        System.out.println("HUNDRED_BOSS effective HP="+boss.getMaxHealth()+" L2="+cap.getLevel()+" attack="+boss.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
        IItemHandler inv=boss.getCapability(Capabilities.ItemHandler.ENTITY,null);
        check(inv!=null&&inv.getSlots()>6,"actual NPC Gu inventory attached");
        for(int i=1;i<=6;i++)check(!inv.getStackInSlot(i).isEmpty(),"native equipped Gu slot "+i+" "+BuiltInRegistries.ITEM.getKey(inv.getStackInSlot(i).getItem()));
        if(Hundred1122.enabled()){
            check(Hundred1122.hasCombatGoal(boss),"11.22 native active NPC combat goal attached");
            p.setInvulnerable(false);
            try{
                boss.setTarget(p);
                var goal=(net.minecraft.world.entity.ai.goal.Goal)Class.forName("com.guzhenrenlibrary.npc.combat.NpcCombat").getMethod("goal",Mob.class).invoke(null,boss);
                check(goal.canUse(),"11.22 native combat AI can engage the survival participant; target="+boss.getTarget()+" alive="+p.isAlive()+" invulnerable="+p.isInvulnerable());
            }finally{p.setInvulnerable(true);}
            var actual=Hundred1122.inventory(boss);int occupied=0;
            for(int i=0;i<actual.getSlots();i++)if(!actual.getStackInSlot(i).isEmpty())occupied++;
            check(occupied==6,"11.22 actual AI inventory contains only the six verified Gu");
            for(int i=1;i<=6;i++)check(ItemStack.isSameItemSameComponents(actual.getStackInSlot(i-1),inv.getStackInSlot(i)),"11.22 AI inventory matches native Gu slot "+i);
        }
        var saved=HundredState.load(s.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
        check(saved.finalBossExpected&&saved.finalBossSpawned&&saved.finalBossId.equals(boss.getUUID())&&!saved.finalBossDefeated,"boss identity/phase survive NBT roundtrip");
        var legacy=s.save(new CompoundTag(),server.registryAccess());legacy.remove("finalBossExpected");legacy.remove("finalBossSpawned");legacy.remove("finalBossId");
        check(!HundredState.load(legacy,server.registryAccess()).finalBossExpected,"old save does not acquire an unsolicited duplicate boss");
        check(!HundredSpawner.spawnFinalBoss(l,p,s),"duplicate spawn rejected");
        var natural=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("guzhenren",HundredFinalBoss.ID)).create(l);
        check(!HundredFinalBoss.isBoss(natural)&&HundredFinalBoss.of(natural)==null,"natural NPC has no mode scope");natural.discard();
        boss.setNoAi(true);boss.setTarget(null);boss.getNavigation().stop();
        var scope=HundredFinalBoss.of(boss);
        BlockPos wall=new BlockPos(8,-60,8),chest=wall.above(),torch=wall.above(2);
        l.setBlock(wall,Blocks.STONE.defaultBlockState(),3);l.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);l.setBlock(torch,Blocks.TORCH.defaultBlockState(),3);
        var be=(ChestBlockEntity)l.getBlockEntity(chest);be.setItem(0,new ItemStack(Items.DIAMOND,7));
        var wolf=EntityType.WOLF.create(l);wolf.moveTo(10,-60,8,0,0);wolf.setTame(true,true);wolf.setOwnerUUID(p.getUUID());l.addFreshEntity(wolf);
        var villager=EntityType.VILLAGER.create(l);villager.moveTo(11,-60,8,0,0);l.addFreshEntity(villager);
        HundredFinalBoss.run(scope,()->{
            l.setBlock(chest,Blocks.AIR.defaultBlockState(),3);l.destroyBlock(wall,true);
            l.destroyBlock(torch,false);l.explode(boss,8,-59,8,6,Level.ExplosionInteraction.TNT);
            var targets=l.getEntitiesOfClass(Entity.class,new AABB(-100,-80,-100,100,50,100));
            check(targets.contains(p)&&!targets.contains(wolf)&&!targets.contains(villager),"native entity query includes participant and excludes pet/NPC");
            check(!wolf.addEffect(new MobEffectInstance(MobEffects.POISON,400,3)),"pet effect protected");
            wolf.hurt(l.damageSources().mobAttack(boss),50);
        });
        check(l.getBlockState(wall).is(Blocks.STONE)&&l.getBlockState(chest).is(Blocks.CHEST)&&l.getBlockState(torch).is(Blocks.TORCH),"stone/container/zero-hardness fixture survives scoped direct writes and TNT");
        check(be.getItem(0).getCount()==7&&wolf.getHealth()==wolf.getMaxHealth(),"container content and pet health intact");
        var playerDrop=new ItemEntity(l,p.getX(),p.getY(),p.getZ(),new ItemStack(Items.DIAMOND));
        HundredFinalBoss.run(scope,()->check(l.addFreshEntity(playerDrop),"player item spawn not intercepted by NPC scope"));
        check(!playerDrop.getPersistentData().hasUUID(HundredFinalBoss.CHILD),"player item has no spell ownership marker");
        BlockPos unloaded=new BlockPos(100000,-60,100000);
        check(!l.hasChunkAt(unloaded),"unloaded chunk fixture");
        HundredFinalBoss.run(scope,()->{
            check(l.getBlockState(unloaded).is(Blocks.BARRIER),"native ray treats unloaded terrain as blocked");
            check(EntityType.ZOMBIE.spawn(l,unloaded,MobSpawnType.MOB_SUMMONED)==null,"native spawn helper does not request unloaded chunk");
        });
        check(!l.hasChunkAt(unloaded),"spell probing did not load chunk");
        if(Hundred1122.enabled())HundredFinalBoss.run(scope,()->{
            var unreviewed=EntityType.CREEPER.create(l);unreviewed.moveTo(boss.position());
            check(!l.addFreshEntity(unreviewed)&&unreviewed.isRemoved(),"11.22 unreviewed scoped summons are rejected");
        });
        p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,400,0));
        HundredFinalBoss.run(scope,()->{
            check(!p.addEffect(new MobEffectInstance(MobEffects.REGENERATION,800,2)),"pre-existing natural effect preserved");
            p.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,400,1));
        });
        check(HundredFinalBoss.ownsEffect(p,MobEffects.WEAKNESS)&&!HundredFinalBoss.ownsEffect(p,MobEffects.REGENERATION),"only mode-applied effect owned");
        // Bypass only the native 60-tick opening silence in this focused cast fixture.
        boss.removeAllEffects();boss.getPersistentData().remove(HundredFinalBoss.EFFECTS);
        // Use the actual NPC inventory -> swing -> Gu dispatcher, not fabricated replacement attacks.
        for(int slot=1;slot<=6;slot++){
            final int id=slot;vars.zhenyuan=vars.zuida_zhenyuan;
            if(slot==5)boss.setHealth(boss.getMaxHealth()/2);
            HundredFinalBoss.run(scope,()->nativeCast(boss,inv,id));
            check(boss.getMainHandItem().isEmpty()&&!inv.getStackInSlot(slot).isEmpty(),"native Gu swing dispatcher slot "+slot+" restores empty hand");
            check(vars.zhuanshu==6,"Gu cast does not mutate actual rank six");
            if(slot==5)check(boss.getHealth()>boss.getMaxHealth()/2,"native spring Gu actually heals (native amount, not assumed full HP)");
            if(slot==6)check(boss.hasEffect(net.guzhenren.init.GuzhenrenModMobEffects.WEI_LI_FAN_BEI),"native Gongbei actually applies power buff at rank six");
        }
        for(int i=0;i<40;i++){
            vars.zhenyuan=vars.zuida_zhenyuan;
            boss.getPersistentData().putDouble("CD",0);boss.getPersistentData().putDouble("杀招CD",9999);
            boss.hurt(l.damageSources().generic(),0);
        }
        for(int i=0;i<20;i++){
            vars.zhenyuan=vars.zuida_zhenyuan;
            boss.getPersistentData().putDouble("CD",9999);boss.getPersistentData().putDouble("杀招CD",0);
            boss.hurt(l.damageSources().generic(),0);
        }
        HundredRuntimeTests.after(100,()->{try{
        Set<String> types=new HashSet<>(observedChildren);
        if(Hundred1122.enabled())check(vars.zhuanshu==6&&vars.dahen_qidao==3500,"11.22 library ticks preserve actual rank six and native path marks");
        for(Entity e:l.getEntitiesOfClass(Entity.class,boss.getBoundingBox().inflate(100)))
            if(e.getPersistentData().hasUUID(HundredFinalBoss.CHILD))types.add(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath());
        System.out.println("HUNDRED_BOSS native children "+types);
        check(types.contains("qitunliuhetexiao")&&types.contains("mingsishajietexiao"),"both native named finishers generated their actual effects");
        check(types.contains("qidaohuotexiao_51")&&types.contains("qidaoxueqitexiao_51")&&types.contains("qidaojinqitexiao_51")&&types.contains("qidaoshaqitexiao_51"),"native counter branches generated actual effects");
        check(HundredFinalBoss.pending(server)>0&&HundredFinalBoss.pending(server)<=4096&&HundredFinalBoss.children(server)<=128,"native delayed work and child budgets bounded");
        check(s.liveInRaid()==1,"skill children do not consume primary kill count");
        double story=p.getData(GuzhenrenModVariables.PLAYER_VARIABLES).zhuxian;
        var itemsBefore=new HashSet<UUID>();for(var item:l.getEntitiesOfClass(ItemEntity.class,boss.getBoundingBox().inflate(100)))itemsBefore.add(item.getUUID());
        vars.zhenyuan=0;boss.getPersistentData().putDouble("CD",99999);boss.getPersistentData().putDouble("杀招CD",99999);
        // A real player source is necessary; source-less genericKill returns early in the native death procedure.
        boss.die(l.damageSources().playerAttack(p));boss.setHealth(0);
        HundredRuntimeTests.after(45,()->{
            try{
                check(s.clock.status()==HundredClock.Status.COMPLETE&&s.finalBossDefeated&&s.killed==s.totalPlanned&&s.bossKilled==s.bossPlanned,"actual player-source boss death completes final challenge");
                check(p.getData(GuzhenrenModVariables.PLAYER_VARIABLES).zhuxian==story,"native death did not overwrite player storyline");
                check(l.getEntitiesOfClass(ItemEntity.class,boss.getBoundingBox().inflate(100)).stream().allMatch(e->itemsBefore.contains(e.getUUID())),"no native direct boss drops");
                check(HundredFinalBoss.pending(server)==0&&HundredFinalBoss.children(server)==0,"death invalidates queued callbacks and children");
                check(!p.hasEffect(MobEffects.WEAKNESS)&&p.hasEffect(MobEffects.REGENERATION),"mode effect cleared without removing natural effect");
                check(!wolf.isRemoved()&&!villager.isRemoved(),"natural pet/NPC survive mode cleanup");
                check(!playerDrop.isRemoved(),"player drop survives death and mode cleanup");
                playerDrop.discard();
                l.destroyBlock(torch,false);check(l.getBlockState(torch).isAir(),"unscoped ordinary block writes still work");
                wolf.discard();villager.discard();release.run();
                System.out.println("HUNDRED_BOSS SUMMARY PASS "+passed+"; native runtime automation, NOT human combat balance certification");
            }catch(Throwable ex){fail(ex);}
        });
        }catch(Throwable ex){fail(ex);}});
    }
    private static void fail(Throwable ex){ex.printStackTrace();release.run();System.out.println("HUNDRED_BOSS FAIL");}
    static void nativeCast(Mob boss,IItemHandler inv,int slot){
        if(Hundred1122.enabled()){Hundred1122.cast(boss,Hundred1122.inventory(boss).getStackInSlot(slot-1));return;}
        try{Class.forName("net.guzhenren.procedures.GuShiGuChong1Procedure").getMethod("execute",Entity.class,double.class).invoke(null,boss,(double)slot);}
        catch(ReflectiveOperationException e){throw new IllegalStateException(e);}
    }
}
