package net.guzhenren.malice.test;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.hundred.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;

public final class HundredBossLifecycleTests {
    private static int passed;
    private static void check(boolean v,String name){if(!v)throw new AssertionError(name);System.out.println("HUNDRED_BOSS_LIFE PASS "+(++passed)+" "+name);}
    private static Mob fixture(MinecraftServer server,ServerPlayer p) throws Exception {
        var s=HundredState.get(server);s.clock.setDay(100);
        var warn=HundredController.class.getDeclaredMethod("warn",MinecraftServer.class,HundredState.class,boolean.class,long.class);warn.setAccessible(true);
        warn.invoke(null,server,s,true,HundredRules.FINAL_TICK);
        s.phase=HundredState.Phase.ACTIVE;s.warningTicks=0;s.wave=2;s.killed=s.realmPlan.length;
        for(int n=0;n<20&&!s.finalBossSpawned;n++)HundredSpawner.spawnFinalBoss(p.serverLevel(),p,s);
        check(s.finalBossSpawned,"test fixture creates one real boss after simulated cleared beasts");
        var boss=(Mob)p.serverLevel().getEntity(s.finalBossId);boss.setNoAi(true);boss.setTarget(null);return boss;
    }
    public static void run(MinecraftServer server) throws Exception {
        passed=0;var l=server.overworld();
        var p=new FakePlayer(l,new GameProfile(UUID.randomUUID(),"BossLife"));p.setGameMode(GameType.SURVIVAL);p.moveTo(0,-60,0,0,0);
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var cf=net.minecraft.network.Connection.class.getDeclaredField("channel");cf.setAccessible(true);cf.set(p.connection.getConnection(),channel);
        var f=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");f.setAccessible(true);
        @SuppressWarnings("unchecked") var players=(List<ServerPlayer>)f.get(server.getPlayerList());players.add(p);
        Runnable detach=()->{players.remove(p);channel.finishAndReleaseAll();};
        HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
        Mob boss=fixture(server,p);var oldScope=HundredFinalBoss.of(boss);var s=HundredState.get(server);
        var escaped=new AtomicBoolean();
        HundredFinalBoss.run(oldScope,()->{
            HundredFinalBoss.enqueue(200,()->escaped.set(true));
            var type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("guzhenren","sungushititexiao"));
            for(int i=0;i<140;i++){var e=type.create(l);e.moveTo(boss.getX(),boss.getY(),boss.getZ());l.addFreshEntity(e);}
        });
        check(HundredFinalBoss.children(server)==128,"hard child cap 128 enforced");
        check(s.entities.size()==1,"128 spell effects do not change primary quota");
        s.elapsed=HundredConfig.TIMEOUT_SECONDS.get()*20;
        HundredRuntimeTests.after(4,()->{try{
            check(s.clock.status()==HundredClock.Status.WAIT_RETRY&&HundredRules.day(s.clock.ticks())==100,"boss timeout freezes day100 for admin retry");
            check(boss.isRemoved()&&HundredFinalBoss.children(server)==0&&HundredFinalBoss.pending(server)==0,"timeout removes only owned boss/effects and invalidates queued work");
            check(!escaped.get()&&!s.finalBossDefeated,"timeout never executes stale callback or grants victory");
            check(HundredController.command(server,"retry",0)==null,"administrator retry accepted");
            Mob next=fixture(server,p);
            check(!next.getUUID().equals(boss.getUUID())&&s.entities.size()==1,"retry produces one fresh boss identity");
            HundredFinalBoss.run(oldScope,()->escaped.set(true));check(!escaped.get(),"old raid scope cannot act in retry");
            s.setDirty();detach.run();
            System.out.println("HUNDRED_BOSS_LIFE SUMMARY PASS "+passed+"; active boss fixture saved for actual restart");
        }catch(Throwable ex){ex.printStackTrace();HundredController.command(server,"stop",0);detach.run();System.out.println("HUNDRED_BOSS FAIL");}});
    }
    public static void restart(MinecraftServer server){
        passed=0;var s=HundredState.get(server);
        check(s.finalBossExpected&&s.finalBossSpawned&&s.finalBossId!=null&&!s.finalBossDefeated,"actual restart retains interrupted boss identity");
        check(s.phase==HundredState.Phase.IDLE&&s.clock.status()==HundredClock.Status.WAIT_RETRY&&HundredRules.day(s.clock.ticks())==100,"actual restart converts active boss siege to day100 interruption");
        var e=server.overworld().getEntity(s.finalBossId);check(e==null||e.isRemoved(),"interrupted boss not automatically replayed");
        check(HundredFinalBoss.children(server)==0&&HundredFinalBoss.pending(server)==0,"no stale effect/queue replay after JVM restart");
        check(HundredController.command(server,"retry",0)==null,"retry works after actual restart");
        HundredController.command(server,"stop",0);
        System.out.println("HUNDRED_BOSS_RESTART SUMMARY PASS "+passed);
    }
}
