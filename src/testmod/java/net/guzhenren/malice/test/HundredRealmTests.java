package net.guzhenren.malice.test;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.hundred.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Actual 9.8 native identities, private configs, native block protection and death tails. */
public final class HundredRealmTests {
    private static int passed;
    private static boolean observingDeath;
    @net.neoforged.bus.api.SubscribeEvent public static void lootJoin(net.neoforged.neoforge.event.entity.EntityJoinLevelEvent event) {
        if(observingDeath&&(event.getEntity() instanceof ItemEntity||event.getEntity() instanceof ExperienceOrb))
            System.out.println("HUNDRED_REALM LOOT_JOIN "+event.getEntity()+" stack="+Arrays.toString(Thread.currentThread().getStackTrace()));
    }
    private static void check(boolean ok,String text) {if(!ok)throw new AssertionError(text);System.out.println("HUNDRED_REALM PASS "+(++passed)+" "+text);}
    public static void run(MinecraftServer server) throws ReflectiveOperationException {
        passed=0;ServerLevel l=server.overworld();HundredState s=HundredState.get(server);
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        FakePlayer p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"RealmFixture"));p.moveTo(0,-60,0,0,0);
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var channelField=net.minecraft.network.Connection.class.getDeclaredField("channel");channelField.setAccessible(true);
        channelField.set(p.connection.getConnection(),channel);
        int[] days={1,11,31,51,76,100};
        List<net.minecraft.world.phys.AABB> deathAreas=new ArrayList<>();
        BlockPos container=new BlockPos(64,-55,64);
        try {
            for(int day:days) {
                HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
                s.clock.setDay(day);s.phase=HundredState.Phase.ACTIVE;s.dimension=l.dimension().location().toString();s.raid=UUID.randomUUID();
                s.participants.add(p.getUUID());s.origins.put(p.getUUID(),new HundredState.Origin(0,-60,0));s.finalRaid=day==100;
                int realm=HundredRules.realm(day);
                check(HundredSpawner.spawn(l,p,s,day==100?2:0,realm),"day "+day+" actually spawns native realm "+realm);
                Mob mob=(Mob)l.getEntity(s.entities.keySet().stream().filter(s::current).findFirst().orElseThrow());
                String id=BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath();
                check(HundredRealms.pool(realm).contains(id)&&mob.getPersistentData().getInt(HundredSafety.REALM)==realm,"day "+day+" real entity type and saved realm match "+id);
                var cap=HundredSafety.holder().getExisting(mob).orElseThrow();
                check(cap.isInitialized()&&cap.getLevel()>0&&cap.getLevel()<=300&&HundredSafety.traitsSafe(cap),"native realm L2 initialized, capped and safe");
                check(cap.getConfigCache(mob).difficulty().base()==HundredConfig.REALM_BASE_LEVELS[realm].get()
                        &&cap.getConfigCache(mob).maxTraitCount==HundredConfig.REALM_TRAIT_CAPS[realm].get(),"five-realm config used instead of legacy three-role budget");
                l.setBlockAndUpdate(container,Blocks.CHEST.defaultBlockState());
                ChestBlockEntity chest=(ChestBlockEntity)l.getBlockEntity(container);chest.setItem(0,new ItemStack(Items.DIAMOND,7));
                var before=chest.saveWithFullMetadata(l.registryAccess());
                net.guzhenren.procedures.POHUAIFANGKUAIProcedure.execute(l,64,-60,64,mob);
                check(l.getBlockEntity(container)==chest&&before.equals(chest.saveWithFullMetadata(l.registryAccess())),"marked native terrain-breaking call cannot destroy chest or contents");
                Mob natural=(Mob)mob.getType().create(l);
                if(realm==4) {
                    // 兽皇池 6 只都自带单体血条：任何一只漏拦都会与"蛊界百天"进度条叠在一起。
                    for(String rid:HundredRealms.pool(4)) {
                        var probeType=BuiltInRegistries.ENTITY_TYPE.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("guzhenren",rid));
                        Mob probe=(Mob)probeType.create(l);
                        probe.getPersistentData().putUUID(HundredSafety.RAID,s.raid);
                        probe.getPersistentData().putInt(HundredSafety.ROLE,2);
                        probe.getPersistentData().putInt(HundredSafety.REALM,4);
                        probe.moveTo(0,-59,0,0,0);
                        l.addFreshEntity(probe);
                        java.lang.reflect.Field barField;
                        try {barField=probe.getClass().getDeclaredField("bossInfo");}
                        catch(NoSuchFieldException e) {check(false,"realm 4 member "+rid+" carries no native bossbar");continue;}
                        barField.setAccessible(true);
                        probe.startSeenByPlayer(p);
                        check(((net.minecraft.server.level.ServerBossEvent)barField.get(probe)).getPlayers().isEmpty(),"marked "+rid+" does not add a native per-entity bossbar");
                        probe.discard();s.entities.remove(probe.getUUID());
                    }
                    var bossField=natural.getClass().getDeclaredField("bossInfo");bossField.setAccessible(true);
                    natural.startSeenByPlayer(p);
                    check(((net.minecraft.server.level.ServerBossEvent)bossField.get(natural)).getPlayers().contains(p),"unmarked emperor retains its native bossbar");
                    natural.stopSeenByPlayer(p);
                    check(((net.minecraft.server.level.ServerBossEvent)bossField.get(natural)).getPlayers().isEmpty(),"native emperor tracking removal still works");
                }
                net.guzhenren.procedures.POHUAIFANGKUAIProcedure.execute(l,64,-60,64,natural);
                check(l.isEmptyBlock(container),"same native call on unmarked fixture retains original behavior");natural.discard();
                var beforeBox=mob.getBoundingBox();
                ItemEntity boundarySentinel=null;
                if(realm==3) {
                    // Offset from the actual box edge, not the entity centre: rank-3 beasts differ in
                    // width, and a fixed centre offset of 5.8 already fell inside inflate(5) for the
                    // wider ones, which made this regression check pass or fail by spawn luck.
                    double offset=(beforeBox.maxX-mob.getX())+5.4;
                    boundarySentinel=new ItemEntity(l,mob.getX()+offset,mob.getY(),mob.getZ(),new ItemStack(Items.APPLE));
                    l.addFreshEntity(boundarySentinel);
                }
                int items=l.getEntitiesOfClass(ItemEntity.class,beforeBox.inflate(5)).size();
                var fixedArea=beforeBox.inflate(16);
                Set<UUID> beforeItems=new HashSet<>();
                for(ItemEntity item:l.getEntitiesOfClass(ItemEntity.class,fixedArea))beforeItems.add(item.getUUID());
                deathAreas.add(fixedArea);
                observingDeath=true;
                try{mob.hurt(l.damageSources().genericKill(),Float.MAX_VALUE);}finally{observingDeath=false;}
                check(mob.isDeadOrDying(),"native realm can actually die");
                System.out.println("HUNDRED_REALM death diagnostics beforeItems="+items+" beforeBox="+beforeBox+" afterBox="+mob.getBoundingBox()+" afterItems="+l.getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(5)));
                if(boundarySentinel!=null) {
                    check(!beforeBox.inflate(5).intersects(boundarySentinel.getBoundingBox())
                            &&mob.getBoundingBox().inflate(5).intersects(boundarySentinel.getBoundingBox())
                            &&l.getEntitiesOfClass(ItemEntity.class,mob.getBoundingBox().inflate(5)).size()!=items,
                            "regression: native death expands bounds and makes the old item-count query include a pre-existing sentinel");
                }
                check(l.getEntitiesOfClass(ItemEntity.class,fixedArea).stream().allMatch(item->beforeItems.contains(item.getUUID())),"native realm death creates no immediate extra item UUIDs in fixed area");
                if(boundarySentinel!=null)boundarySentinel.discard();
                System.out.println("HUNDRED_REALM identity day="+day+" id="+id+" level="+cap.getLevel()+" maxHealth="+mob.getMaxHealth());
            }
        }finally{HundredController.command(server,"stop",0);p.discard();channel.finishAndReleaseAll();}
        // Native death procedures may queue work: immediate checks alone cannot prove no delayed loot.
        Set<UUID> existingLoot=new HashSet<>();
        for(var area:deathAreas)for(Entity entity:l.getEntities((Entity)null,area,
                e->e instanceof ItemEntity||e instanceof ExperienceOrb))existingLoot.add(entity.getUUID());
        HundredRuntimeTests.after(100,()->{
            for(var area:deathAreas)check(l.getEntities((Entity)null,area,
                    e->(e instanceof ItemEntity||e instanceof ExperienceOrb)&&!existingLoot.contains(e.getUUID())).isEmpty(),
                    "native death area has no new delayed item/XP after 100 real server ticks");
            System.out.println("HUNDRED_REALM SUMMARY PASS "+passed+"; includes 100-tick delayed death observation");
        });
    }
}
