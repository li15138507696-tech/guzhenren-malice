package net.guzhenren.malice.test;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.hundred.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.util.FakePlayer;

/**
 * Exercises the five-phase curve through the real config and the real warn() path:
 * with phase weights ON, the frozen formation must match HundredPhases for every
 * phase boundary, and the raid interval must follow the active phase. The flag is
 * restored afterwards so later suites and the saved world keep the shipped default.
 */
public final class HundredPhaseTests {
    private static int passed;
    private static boolean shipped;
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("HUNDRED_PHASE PASS "+(++passed)+" "+text);}
    @SuppressWarnings("unchecked") public static void run(MinecraftServer server) throws ReflectiveOperationException {
        passed=0;
        var level=server.overworld();
        var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"PhaseFixture"));
        player.setGameMode(GameType.SURVIVAL);player.moveTo(0,-60,0,0,0);player.setInvulnerable(true);
        var channel=new io.netty.channel.embedded.EmbeddedChannel();
        var field=net.minecraft.network.Connection.class.getDeclaredField("channel");field.setAccessible(true);field.set(player.connection.getConnection(),channel);
        var pf=net.minecraft.server.players.PlayerList.class.getDeclaredField("players");pf.setAccessible(true);
        var players=(List<ServerPlayer>)pf.get(server.getPlayerList());players.add(player);
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,server);
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,server);level.setDayTime(6000);
        shipped=HundredConfig.PHASE_WEIGHTS_ENABLED.get();
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);HundredConfig.PHASE_WEIGHTS_ENABLED.set(true);
        try { runDays(server,player,0); }
        finally {
            HundredConfig.PHASE_WEIGHTS_ENABLED.set(shipped);
            HundredController.command(server,"stop",0);
            players.remove(player);player.discard();channel.finishAndReleaseAll();
        }
    }
    private static void runDays(MinecraftServer server,ServerPlayer player,int test) {
        int[] days={1,20,21,40,41,60,61,80,81,99,100};
        if(test==days.length) { HundredConfig.PHASE_WEIGHTS_ENABLED.set(shipped); verifyOff(server); return; }
        try {
            int day=days[test];boolean terminal=day==100;
            var s=HundredState.get(server);
            HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
            s.clock.setDay(day);
            var warn=HundredController.class.getDeclaredMethod("warn",MinecraftServer.class,HundredState.class,boolean.class,long.class);
            warn.setAccessible(true);
            long due=s.clock.ticks()+5*HundredRules.DAY;
            warn.invoke(null,server,s,terminal,due);
            int phase=HundredConfig.phase(day);
            check(phase==HundredPhases.phase(day,HundredPhases.DEFAULT_LAST_DAYS),"day "+day+" maps to phase "+phase);
            int beasts=2*s.perWave;
            int extra=terminal?HundredConfig.FINAL_BOSSES.get():0;
            int[] expected=HundredPhases.plan(beasts,HundredPhases.DEFAULT_WEIGHTS[phase-1],extra);
            check(s.realmPlan.length==expected.length&&s.realmPlan.length==s.totalPlanned,"day "+day+" frozen plan matches the beast ledger");
            check(Arrays.equals(expected,s.realmPlan),"day "+day+" formation equals HundredPhases.plan for phase "+phase);
            check(Arrays.equals(s.realmPlan,HundredConfig.raidPlan(day,s.perWave,extra)),"day "+day+" config raidPlan delegates to the phase curve");
            check(s.bossPlanned==(terminal?1:0),"day "+day+" NPC boss sits outside the beast ledger");
            long expectedInterval=HundredPhases.intervalDays(phase,HundredPhases.DEFAULT_INTERVAL_DAYS)*HundredRules.DAY;
            check(HundredConfig.intervalFor(day)==expectedInterval,"day "+day+" raid interval follows phase "+phase);
            if(!terminal)check(s.nextRaid==due+expectedInterval,"day "+day+" next raid scheduled with the phase interval");
            int[] counts=new int[5];for(int realm:s.realmPlan)counts[realm]++;
            System.out.println("HUNDRED_PHASE day="+day+" phase="+phase+" total="+s.totalPlanned+" boss="+s.bossPlanned+" mix="+Arrays.toString(counts));
            runDays(server,player,test+1);
        } catch(AssertionError ex) {
            System.out.println("HUNDRED_PHASE FAIL");throw ex;
        } catch(Throwable ex) {
            System.out.println("HUNDRED_PHASE FAIL "+ex);throw new AssertionError(ex.toString());
        }
    }
    private static void verifyOff(MinecraftServer server) {
        var s=HundredState.get(server);
        check(!HundredConfig.phaseWeightsEnabled(),"phase curve restored to the shipped default");
        check(HundredConfig.intervalFor(100)==HundredConfig.interval(),"phase OFF falls back to the legacy interval");
        HundredConfig.UNVALIDATED_TEST_POOL.set(false);
        System.out.println("HUNDRED_PHASE SUMMARY PASS "+passed+"; five-phase curve through real config and warn(), NOT player combat");
    }
}
