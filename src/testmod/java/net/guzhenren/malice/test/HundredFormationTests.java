package net.guzhenren.malice.test;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.hundred.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;

/** Real controller/waves and native spawn identities; genericKill is not combat acceptance. */
public final class HundredFormationTests {
    private static int passed;
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("HUNDRED_FORMATION PASS "+(++passed)+" "+text);}
    @SuppressWarnings("unchecked")
    public static void run(MinecraftServer server) throws ReflectiveOperationException {
        passed=0;
        var level=server.overworld();
        FakePlayer player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"FormationTest"));
        player.setGameMode(GameType.SURVIVAL);player.moveTo(0,-60,0,0,0);player.setInvulnerable(true);
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var channelField=net.minecraft.network.Connection.class.getDeclaredField("channel");channelField.setAccessible(true);
        channelField.set(player.connection.getConnection(),channel);
        var playersField=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");playersField.setAccessible(true);
        List<ServerPlayer> players=(List<ServerPlayer>)playersField.get(server.getPlayerList());players.add(player);
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);HundredConfig.BASE_COUNT.set(8);HundredConfig.EXTRA_COUNT.set(0);HundredConfig.WAVE_CAP.set(24);
        Runnable cleanup=()->{HundredController.command(server,"stop",0);players.remove(player);player.discard();channel.finishAndReleaseAll();};
        runDay(server,player,cleanup,0);
    }
    private static void runDay(MinecraftServer server,ServerPlayer player,Runnable cleanup,int test) {
        int[] days={11,31,51,76,99,100};
        if(test==days.length){cleanup.run();System.out.println("HUNDRED_FORMATION SUMMARY PASS "+passed+"; real spawn/wave controller, NOT player combat");return;}
        try {
            HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
            var s=HundredState.get(server);s.clock.setDay(days[test]);
            var warn=HundredController.class.getDeclaredMethod("warn",MinecraftServer.class,HundredState.class,boolean.class,long.class);warn.setAccessible(true);
            warn.invoke(null,server,s,days[test]==100,s.clock.ticks());
            int[] expected=s.realmPlan.clone();
            check(expected.length==s.totalPlanned&&s.bossPlanned==(s.finalBossExpected?1:0),"day "+days[test]+" fixed plan matches beast budget, separate NPC boss");
            var loaded=HundredState.load(s.save(new CompoundTag(),server.registryAccess()),server.registryAccess());
            check(Arrays.equals(expected,loaded.realmPlan),"composition survives actual NBT roundtrip");
            if(days[test]==76)s.clock.setDay(99);
            s.warningTicks=0;s.nextRaid=Long.MAX_VALUE;
            poll(server,player,cleanup,test,expected,new ArrayList<>(),new HashSet<>(),0);
        }catch(Throwable ex){ex.printStackTrace();cleanup.run();System.out.println("HUNDRED_FORMATION FAIL");}
    }
    private static void poll(MinecraftServer server,ServerPlayer player,Runnable cleanup,int test,int[] expected,List<Integer> actual,Set<UUID> seen,int elapsed) {
        HundredRuntimeTests.after(20,()->{
            try {
                var s=HundredState.get(server);
                for(UUID id:new ArrayList<>(s.entities.keySet()))if(seen.add(id)) {
                    Mob mob=(Mob)player.serverLevel().getEntity(id);
                    check(mob!=null,"reserved native mob exists");
                    if(HundredFinalBoss.isBoss(mob)){
                        check(test==5&&actual.size()==expected.length,"six-rank boss appears only after full final beast plan");
                        mob.hurt(player.damageSources().genericKill(),Float.MAX_VALUE);continue;
                    }
                    int realm=mob.getPersistentData().getInt(HundredSafety.REALM);
                    check(actual.size()<expected.length&&realm==expected[actual.size()],"actual spawn follows frozen mixed plan");
                    check(HundredRealms.pool(realm).contains(BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getPath()),"actual native type matches assigned realm");
                    actual.add(realm);mob.hurt(player.damageSources().genericKill(),Float.MAX_VALUE);
                }
                if(s.phase==HundredState.Phase.IDLE) {
                    check(actual.size()==expected.length&&s.killed==expected.length&&s.bossKilled==(s.finalBossExpected?1:0),"both waves and optional final NPC complete without duplicate leaders");
                    long emperors=actual.stream().filter(r->r==4).count();
                    if(test==3)check(emperors==1,"day76 retains exactly ONE emperor despite clock moved to day99 mid-raid");
                    System.out.println("HUNDRED_FORMATION composition="+actual+" emperors="+emperors);
                    runDay(server,player,cleanup,test+1);return;
                }
                if(elapsed>=1200)throw new AssertionError("formation controller timeout");
                poll(server,player,cleanup,test,expected,actual,seen,elapsed+20);
            }catch(Throwable ex){ex.printStackTrace();cleanup.run();System.out.println("HUNDRED_FORMATION FAIL");}
        });
    }
}
