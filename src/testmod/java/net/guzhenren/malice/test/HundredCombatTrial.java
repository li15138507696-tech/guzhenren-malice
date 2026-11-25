package net.guzhenren.malice.test;

import java.util.*;
import net.guzhenren.malice.hundred.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Real network client, normal attacks and respawn packets. Test-world gear/settings only. */
public final class HundredCombatTrial {
    private static MinecraftServer server;
    private static ServerPlayer player;
    private static int elapsed, stage, hitsOut, hitsIn;
    private static long beforeDeath;
    private static UUID challenge;
    private static boolean respawned;
    private static ServerPlayer buddy;
    private static int multiStage=-1;
    private static UUID firstGroup;
    private static final Map<BlockPos,net.minecraft.world.level.block.state.BlockState> blocks=new HashMap<>();
    private static net.minecraft.nbt.CompoundTag chestNbt;
    private static BlockPos chestPos;
    public static void start(MinecraftServer srv) {
        start(srv,false);
    }
    public static void start(MinecraftServer srv,boolean multi) {
        server=srv;player=srv.getPlayerList().getPlayerByName("HundredClient");
        if(player==null)throw new IllegalStateException("Real HundredClient must connect first");
        elapsed=stage=hitsOut=hitsIn=0;respawned=false;blocks.clear();
        ServerLevel l=player.serverLevel();
        l.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,srv);
        l.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,srv);l.setDayTime(6000);
        player.setGameMode(GameType.SURVIVAL);player.teleportTo(0,-60,0);
        player.setRespawnPosition(l.dimension(),new BlockPos(0,-60,0),0,true,false);
        equip();
        for(int x=8;x<=14;x++)for(int y=-60;y<=-58;y++){
            BlockPos pos=new BlockPos(x,y,8);var b=(x%2==0?Blocks.OAK_PLANKS:Blocks.COBBLESTONE).defaultBlockState();
            l.setBlockAndUpdate(pos,b);blocks.put(pos,b);
        }
        chestPos=new BlockPos(10,-60,7);l.setBlockAndUpdate(chestPos,Blocks.CHEST.defaultBlockState());
        ChestBlockEntity chest=(ChestBlockEntity)l.getBlockEntity(chestPos);
        chest.setItem(0,new ItemStack(Items.DIAMOND,7));chestNbt=chest.saveWithFullMetadata(l.registryAccess());
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        multiStage=-1;
        if(multi) {
            buddy=srv.getPlayerList().getPlayerByName("HundredBuddy");
            if(buddy==null)throw new IllegalStateException("Real HundredBuddy must connect first");
            buddy.setGameMode(GameType.SURVIVAL);buddy.teleportTo(40,-60,0);
            HundredConfig.BASE_COUNT.set(8);HundredConfig.EXTRA_COUNT.set(4);HundredConfig.WAVE_CAP.set(24);
            HundredConfig.WARNING_SECONDS.set(60);HundredConfig.LEAVE_GRACE_SECONDS.set(1);
            HundredController.command(srv,"stop",0);HundredController.command(srv,"start",0);
            var s=HundredState.get(srv);s.clock=HundredClock.restore("RUNNING",120000-1200,false);s.nextRaid=120000;s.setDirty();multiStage=0;
            System.out.println("HUNDRED_COMBAT MULTIPLAYER BEGIN two actual network clients");
        }else startBattle();
    }
    private static void startBattle() {
        HundredConfig.BASE_COUNT.set(1);
        HundredConfig.LEAVE_GRACE_SECONDS.set(30);
        HundredConfig.EXTRA_COUNT.set(0);HundredConfig.WAVE_CAP.set(1);HundredConfig.WARNING_SECONDS.set(3);
        HundredController.command(server,"stop",0);HundredController.command(server,"start",0);
        var s=HundredState.get(server);s.clock=HundredClock.restore("RUNNING",120000-60,false);s.nextRaid=120000;s.setDirty();
        challenge=s.challenge;beforeDeath=s.clock.ticks();
        System.out.println("HUNDRED_COMBAT BEGIN real client, two single-mob waves, normal survival gear");
    }
    private static void equip() {
        player.getInventory().clearContent();player.getInventory().selected=0;
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        ItemStack sword=new ItemStack(Items.NETHERITE_SWORD);
        sword.enchant(player.registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolderOrThrow(Enchantments.SHARPNESS),5);
        player.setItemSlot(EquipmentSlot.MAINHAND,sword);
        player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.NETHERITE_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.NETHERITE_CHESTPLATE));
        player.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.NETHERITE_LEGGINGS));
        player.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.NETHERITE_BOOTS));
        player.setHealth(player.getMaxHealth());player.getFoodData().setFoodLevel(20);
    }
    @SubscribeEvent public static void join(EntityJoinLevelEvent event) {
        if(server!=null&&event.getEntity() instanceof Mob mob&&HundredSafety.marked(mob))
            mob.setCustomName(Component.literal("HundredCombat"));
    }
    @SubscribeEvent public static void damage(LivingDamageEvent.Post event) {
        if(server==null||event.getNewDamage()<=0)return;
        if(HundredSafety.marked(event.getEntity())&&event.getSource().getEntity()==player)hitsOut++;
        if(event.getEntity()==player&&event.getSource().getEntity() instanceof LivingEntity e&&HundredSafety.marked(e))hitsIn++;
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        if(server!=null&&event.getEntity() instanceof ServerPlayer p&&p.getUUID().equals(player.getUUID())){
            player=p;respawned=true;
            if(stage==0&&multiStage<0) {
                var s=HundredState.get(server);
                if(!s.challenge.equals(challenge)||s.clock.ticks()<beforeDeath)throw new AssertionError("natural combat death reset challenge");
                equip();System.out.println("HUNDRED_COMBAT PASS natural combat death/respawn retained challenge; test fixture resupplied gear");
            }
        }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if(server==null||event.getServer()!=server)return;
        var s=HundredState.get(server);
        if(++elapsed%200==0)System.out.println("HUNDRED_COMBAT progress ticks="+elapsed+" killed="+s.killed+" phase="+s.phase+" health="+player.getHealth()+" hitsOut="+hitsOut+" hitsIn="+hitsIn);
        try {
            if(elapsed>4000)throw new AssertionError("real combat timed out");
            if(multiStage>=0){multiplayer(s);return;}
            if(stage==0&&s.phase==HundredState.Phase.IDLE&&s.killed==2) {
                if(hitsOut==0||hitsIn==0)throw new AssertionError("no confirmed bidirectional combat damage");
                checkBuilding();
                System.out.println("HUNDRED_COMBAT PASS real client killed both waves; hitsOut="+hitsOut+" hitsIn="+hitsIn);
                beforeDeath=s.clock.ticks();challenge=s.challenge;stage=1;
                player.hurt(player.damageSources().genericKill(),Float.MAX_VALUE);
            }else if(stage==1&&respawned&&player.isAlive()) {
                if(!s.challenge.equals(challenge)||s.killed!=2||s.clock.ticks()<beforeDeath||s.clock.status()!=HundredClock.Status.RUNNING)
                    throw new AssertionError("real death/respawn reset challenge progress");
                checkBuilding();HundredController.command(server,"stop",0);
                System.out.println("HUNDRED_COMBAT SUMMARY PASS actual attacks, two waves, incoming damage, death/respawn packet, wall/chest snapshots");server=null;
            }
        }catch(Throwable ex){ex.printStackTrace();HundredController.command(server,"stop",0);server=null;System.out.println("HUNDRED_COMBAT FAIL");}
    }
    private static void multiplayer(HundredState s) {
        switch(multiStage) {
            case 0 -> {
                if(s.phase!=HundredState.Phase.WARNING)return;
                if(s.participants.size()!=2||s.perWave!=12)throw new AssertionError("real grouped clients not 12 per wave");
                System.out.println("HUNDRED_COMBAT PASS actual clients 40 blocks apart grouped; 12 per wave");
                player.teleportTo(500,-60,0);buddy.teleportTo(540,-60,0);multiStage=1;
            }
            case 1 -> {
                if(s.phase!=HundredState.Phase.IDLE)return;
                if(s.killed!=0)throw new AssertionError("leaving warning incorrectly counted victory");
                System.out.println("HUNDRED_COMBAT PASS actual group leaves origins; siege cancels without victory");
                player.teleportTo(0,-60,0);buddy.teleportTo(250,-60,0);
                s.nextRaid=s.clock.ticks()+1200;multiStage=2;
            }
            case 2 -> {
                if(s.phase!=HundredState.Phase.WARNING)return;
                if(s.participants.size()!=1||s.perWave!=8)throw new AssertionError("separated clients not individual groups");
                firstGroup=s.participants.iterator().next();HundredController.command(server,"pause",0);HundredController.command(server,"resume",0);
                s.nextRaid=s.clock.ticks()+1200;multiStage=3;
            }
            case 3 -> {
                if(s.phase!=HundredState.Phase.WARNING)return;
                if(s.participants.size()!=1||s.participants.contains(firstGroup))throw new AssertionError("separated group fairness did not rotate");
                System.out.println("HUNDRED_COMBAT PASS actual clients 250 blocks apart split; oldest group rotates");
                HundredController.command(server,"pause",0);HundredController.command(server,"resume",0);
                player.setGameMode(GameType.CREATIVE);s.nextRaid=s.clock.ticks()+1200;multiStage=4;
            }
            case 4 -> {
                if(s.phase!=HundredState.Phase.WARNING)return;
                if(!s.participants.equals(Set.of(buddy.getUUID())))throw new AssertionError("disconnect trial did not select buddy alone");
                multiStage=5;
            }
            case 5 -> {
                if(server.getPlayerList().getPlayerByName("HundredBuddy")!=null||s.phase!=HundredState.Phase.IDLE)return;
                if(s.killed!=0||s.clock.status()!=HundredClock.Status.RUNNING)throw new AssertionError("disconnect reset challenge or awarded victory");
                System.out.println("HUNDRED_COMBAT PASS actual targeted client disconnected; siege canceled, challenge retained");
                player.setGameMode(GameType.SURVIVAL);player.teleportTo(0,-60,0);multiStage=-1;startBattle();
            }
        }
    }
    private static void checkBuilding() {
        ServerLevel l=player.serverLevel();
        if(blocks.entrySet().stream().anyMatch(e->!l.getBlockState(e.getKey()).equals(e.getValue())))throw new AssertionError("wall damaged");
        if(!(l.getBlockEntity(chestPos) instanceof ChestBlockEntity chest)||!chestNbt.equals(chest.saveWithFullMetadata(l.registryAccess())))throw new AssertionError("chest changed");
    }
}
