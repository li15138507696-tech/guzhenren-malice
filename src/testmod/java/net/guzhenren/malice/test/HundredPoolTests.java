package net.guzhenren.malice.test;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.hundred.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Admission checks for actual 9.8 wolf/leopard; no production attributes or death rules changed. */
public final class HundredPoolTests {
    private static int passed;
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("HUNDRED_POOL PASS "+(++passed)+" "+text);}
    @SuppressWarnings("unchecked") public static void run(MinecraftServer server) throws ReflectiveOperationException {
        passed=0;var level=server.overworld();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"PoolFixture"));
        player.setGameMode(GameType.SURVIVAL);player.moveTo(0,-60,0,0,0);player.setInvulnerable(true);
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var field=net.minecraft.network.Connection.class.getDeclaredField("channel");field.setAccessible(true);field.set(player.connection.getConnection(),channel);
        var pf=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");pf.setAccessible(true);
        var players=(List<ServerPlayer>)pf.get(server.getPlayerList());players.add(player);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,server);level.setDayTime(6000);
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        Runnable release=()->{HundredController.command(server,"stop",0);players.remove(player);player.discard();channel.finishAndReleaseAll();};
        runSpecies(server,player,release,0);
    }
    private static void runSpecies(MinecraftServer server,ServerPlayer player,Runnable release,int test) {
        if(test==2){release.run();System.out.println("HUNDRED_POOL SUMMARY PASS "+passed+"; actual spawn/AI/native drops, not network player combat");return;}
        try {
            String id=test==0?"tu_lang":"bao";
            var level=player.serverLevel();var s=HundredState.get(server);
            HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
            s.clock.setDay(1);s.nextRaid=Long.MAX_VALUE;s.phase=HundredState.Phase.ACTIVE;s.raid=UUID.randomUUID();
            s.dimension=level.dimension().location().toString();s.participants.add(player.getUUID());s.origins.put(player.getUUID(),new HundredState.Origin(0,-60,0));
            s.perWave=1;s.totalPlanned=2;s.spawned=1;s.realmPlan=new int[]{0,0};
            Mob found=null;
            for(int attempt=0;attempt<256;attempt++) {
                if(!HundredSpawner.spawn(level,player,s,0,0))continue;
                Mob mob=(Mob)level.getEntity(s.entities.keySet().iterator().next());
                if(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath().equals(id)){found=mob;break;}
                s.entities.remove(mob.getUUID());mob.discard();
            }
            check(found!=null,id+" actually selected and spawned through ordinary pool");
            final Mob mob=found;
            check(mob.distanceToSqr(player)>=32*32&&mob.distanceToSqr(player)<=64*64,"post-finalize position remains 32..64 blocks");
            check(!HundredGrowth.protectedEntity(mob)&&mob.getPersistentData().getInt(HundredSafety.REALM)==0,"unowned ordinary beast admitted");
            var cap=HundredSafety.holder().getExisting(mob).orElseThrow();
            check(cap.isInitialized()&&cap.getLevel()>0&&cap.getLevel()<=300&&HundredSafety.traitsSafe(cap),"actual L2 init/cap/safe traits");
            check(cap.getConfigCache(mob).difficulty().base()==HundredConfig.REALM_BASE_LEVELS[0].get()
                    &&cap.getConfigCache(mob).maxTraitCount==HundredConfig.REALM_TRAIT_CAPS[0].get(),"native ordinary realm uses private ordinary L2 budget/cap despite legacy species tier");
            Map<BlockPos,net.minecraft.world.level.block.state.BlockState> wall=new HashMap<>();
            for(int x=7;x<=9;x++)for(int y=-60;y<=-58;y++){var pos=new BlockPos(x,y,8);var block=(x%2==0?Blocks.OAK_PLANKS:Blocks.COBBLESTONE).defaultBlockState();level.setBlockAndUpdate(pos,block);wall.put(pos,block);}
            var chestPos=new BlockPos(8,-60,7);level.setBlockAndUpdate(chestPos,Blocks.CHEST.defaultBlockState());
            var chest=(ChestBlockEntity)level.getBlockEntity(chestPos);chest.setItem(0,new ItemStack(Items.DIAMOND,7));var chestNbt=chest.saveWithFullMetadata(level.registryAccess());
            double distance=mob.distanceToSqr(player);
            HundredRuntimeTests.after(120,()->{
                try {
                    check(mob.isAlive()&&HundredController.targetFor(mob)==player&&mob.getTarget()==player,"native beast actively targets eligible player after 120 AI ticks");
                    check(mob.distanceToSqr(player)<distance,"native beast actually advances toward player");
                    check(wall.entrySet().stream().allMatch(e->level.getBlockState(e.getKey()).equals(e.getValue()))&&chestNbt.equals(chest.saveWithFullMetadata(level.registryAccess())),"AI siege leaves wall/chest/seven diamonds unchanged");
                    var area=mob.getBoundingBox().inflate(16);Set<UUID> before=new HashSet<>();
                    for(Entity e:level.getEntities((Entity)null,area,e->e instanceof ItemEntity||e instanceof ExperienceOrb))before.add(e.getUUID());
                    mob.hurt(player.damageSources().genericKill(),Float.MAX_VALUE);
                    check(mob.isDeadOrDying(),"new native beast can actually die");
                    check(level.getEntities((Entity)null,area,e->(e instanceof ItemEntity||e instanceof ExperienceOrb)&&!before.contains(e.getUUID())).isEmpty(),"mode native death creates no immediate new loot/XP");
                    HundredController.command(server,"stop",0);
                    HundredRuntimeTests.after(100,()->{
                        try {
                            check(level.getEntities((Entity)null,area,e->(e instanceof ItemEntity||e instanceof ExperienceOrb)&&!before.contains(e.getUUID())).isEmpty(),"mode death creates no delayed loot/XP after 100 ticks");
                            Mob natural=(Mob)mob.getType().create(level);natural.moveTo(-64,-60,-64,0,0);level.addFreshEntity(natural);
                            var controlArea=natural.getBoundingBox().inflate(8);Set<UUID> previous=new HashSet<>();
                            for(ItemEntity e:level.getEntitiesOfClass(ItemEntity.class,controlArea))previous.add(e.getUUID());
                            natural.hurt(player.damageSources().genericKill(),Float.MAX_VALUE);
                            var drops=level.getEntitiesOfClass(ItemEntity.class,controlArea).stream().filter(e->!previous.contains(e.getUUID())).toList();
                            check(!drops.isEmpty(),"unmarked natural counterpart retains actual original death drops");
                            drops.forEach(Entity::discard);natural.discard();
                            System.out.println("HUNDRED_POOL species="+id+" birthDistance="+Math.sqrt(distance)+" finalDistance="+Math.sqrt(mob.distanceToSqr(player)));
                            runSpecies(server,player,release,test+1);
                        }catch(Throwable ex){ex.printStackTrace();release.run();System.out.println("HUNDRED_POOL FAIL");}
                    });
                }catch(Throwable ex){ex.printStackTrace();release.run();System.out.println("HUNDRED_POOL FAIL");}
            });
        }catch(Throwable ex){ex.printStackTrace();release.run();System.out.println("HUNDRED_POOL FAIL");}
    }
}
