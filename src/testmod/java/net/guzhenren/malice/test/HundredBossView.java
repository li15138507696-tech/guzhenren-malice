package net.guzhenren.malice.test;
import net.guzhenren.malice.hundred.*;
import net.guzhenren.network.GuzhenrenModVariables;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;

/** Connected-client fixture: bypass beast waves only to inspect the NPC and spells. */
public final class HundredBossView {
    @SubscribeEvent public static void drops(LivingDropsEvent event){
        if(event.getEntity() instanceof ServerPlayer p&&p.getPersistentData().getBoolean("HundredBossDeathProbe")){
            if(HundredFinalBoss.scoped()||event.getDrops().stream().anyMatch(e->e.getPersistentData().hasUUID(HundredFinalBoss.CHILD)))
                throw new AssertionError("player drops received NPC scope/ownership");
            System.out.println("HUNDRED_BOSSVIEW PASS player drops outside NPC scope; stacks="+event.getDrops().size());
        }
    }
    @SubscribeEvent public static void death(LivingDeathEvent event){
        if(event.getEntity() instanceof ServerPlayer p&&p.getPersistentData().getBoolean("HundredBossDeathProbe")){
            if(HundredFinalBoss.scoped())throw new AssertionError("player death still in NPC scope");
            System.out.println("HUNDRED_BOSSVIEW PASS real player death processing outside NPC scope");
        }
    }
    public static void start(MinecraftServer server) throws Exception {
        ServerPlayer p=server.getPlayerList().getPlayers().get(0);
        p.teleportTo(0,-60,0);p.setInvulnerable(true);
        HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
        var s=HundredState.get(server);s.clock.setDay(100);
        var warn=HundredController.class.getDeclaredMethod("warn",MinecraftServer.class,HundredState.class,boolean.class,long.class);warn.setAccessible(true);
        warn.invoke(null,server,s,true,HundredRules.FINAL_TICK);s.phase=HundredState.Phase.ACTIVE;s.warningTicks=0;s.wave=2;s.killed=s.realmPlan.length;
        for(int n=0;n<20&&!s.finalBossSpawned;n++)HundredSpawner.spawnFinalBoss(p.serverLevel(),p,s);
        if(!s.finalBossSpawned)throw new AssertionError("client fixture boss missing");
        Mob boss=(Mob)p.serverLevel().getEntity(s.finalBossId);boss.setNoAi(true);boss.setTarget(null);
        boss.teleportTo(12,-60,12);boss.setYRot(180);boss.removeAllEffects();
        var scope=HundredFinalBoss.of(boss);
        for(int i=1;i<=6;i++){final int slot=i;HundredRuntimeTests.after(i*20,()->{
            boss.getData(GuzhenrenModVariables.PLAYER_VARIABLES).zhenyuan=999;
            HundredFinalBoss.run(scope,()->HundredBossTests.nativeCast(boss,boss.getCapability(net.neoforged.neoforge.capabilities.Capabilities.ItemHandler.ENTITY),slot));
            System.out.println("HUNDRED_BOSSVIEW native cast slot "+slot);
        });}
        HundredRuntimeTests.after(230,()->{
            p.getPersistentData().putBoolean("HundredBossDeathProbe",true);
            p.getInventory().add(new ItemStack(Items.DIAMOND,3));
            p.setHealth(0);HundredFinalBoss.run(scope,()->p.die(p.damageSources().mobAttack(boss)));
            System.out.println("HUNDRED_BOSSVIEW requested real player death/respawn probe; challenge remains "+s.clock.status());
        });
    }
}
