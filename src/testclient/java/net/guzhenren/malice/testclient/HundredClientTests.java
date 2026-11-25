package net.guzhenren.malice.testclient;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.bus.api.SubscribeEvent;

/** Isolated visual smoke only. Not part of release. */
@Mod("hundred_client_tests")
public class HundredClientTests {
    private int ticks, waiting;
    private boolean damaged;
    private boolean singleScheduled;
    private volatile boolean singleDone,singleFailed;
    public HundredClientTests(){NeoForge.EVENT_BUS.register(this);}
    @SubscribeEvent public void tick(ClientTickEvent.Post event) {
        Minecraft mc=Minecraft.getInstance();
        if(mc.level!=null&&mc.player!=null) {
            if(Boolean.getBoolean("hundred.singlePermissions")){singlePermissions(mc);return;}
            if(Boolean.getBoolean("hundred.bossView")){bossView(mc);return;}
            if(Boolean.getBoolean("hundred.combat")) {
                combat(mc);return;
            }
            if(++ticks==20)System.out.println("HUNDRED_CLIENT joined actual world "+mc.level.dimension().location());
            if(ticks==100) {
                if(Boolean.getBoolean("hundred.checkDisabledAccessories"))accessories(mc);
                if(Boolean.getBoolean("hundred.checkSingleBossBar")) {
                    try {
                        var field=net.minecraft.client.gui.components.BossHealthOverlay.class.getDeclaredField("events");field.setAccessible(true);
                        var bars=(java.util.Map<?,?>)field.get(mc.gui.getBossOverlay());
                        System.out.println("HUNDRED_CLIENT "+(bars.size()==1?"PASS":"FAIL")+" single mode bossbar; actual="+bars.size());
                    }catch(ReflectiveOperationException ex){System.out.println("HUNDRED_CLIENT FAIL bossbar inspection "+ex);}
                }
                Screenshot.grab(mc.gameDirectory,"hundred-client.png",mc.getMainRenderTarget(),message->{});
                System.out.println("HUNDRED_CLIENT screenshot requested");
            }
            if(ticks==200){System.out.println("HUNDRED_CLIENT completed 200 connected ticks; closing isolated client");mc.stop();}
        }else if(Boolean.getBoolean("hundred.singlePermissions")){
            waiting++;
            if(waiting%100==0&&mc.screen!=null){
                String screen=mc.screen.getClass().getName();
                System.out.println("HUNDRED_CLIENT single waiting screen="+screen+" title="+mc.screen.getTitle().getString());
                var buttons=mc.screen.children().stream().filter(x->x instanceof net.minecraft.client.gui.components.Button).map(x->(net.minecraft.client.gui.components.Button)x).toList();
                System.out.println("HUNDRED_CLIENT single waiting buttons="+buttons.stream().map(x->x.getMessage().getString()).toList());
                Screenshot.grab(mc.gameDirectory,"single-waiting.png",mc.getMainRenderTarget(),m->{});
                // Only acknowledge the copied test world's experimental/backup prompt.
                if(screen.endsWith("BackupConfirmScreen")||screen.contains("ConfirmExperimentalFeatures")){
                    var proceed=buttons.stream().filter(b->{String t=b.getMessage().getString();return t.contains("继续")||t.contains("我知道")||t.contains("Proceed")||t.contains("Load Anyway")||t.contains("加载")&&!t.contains("备份");}).findFirst();
                    proceed.ifPresent(net.minecraft.client.gui.components.Button::onPress);
                }
            }
            if(waiting>2400){System.out.println("HUNDRED_CLIENT FAIL singleplayer test did not enter copied world");mc.stop();}
        }else if(++waiting>2400 || Boolean.getBoolean("hundred.combat")&&ticks>0&&waiting>60){System.out.println("HUNDRED_CLIENT disconnected or timed out; closing isolated client");mc.stop();}
    }
    private void singlePermissions(Minecraft mc){
        ticks++;mc.setScreen(null);
        if(ticks>=20&&!singleScheduled){
            singleScheduled=true;var server=mc.getSingleplayerServer();
            if(server==null){singleFailed=true;}else server.execute(()->{
                try{
                    var cls=Class.forName("net.guzhenren.malice.test.PermissionRuntimeTests");
                    cls.getMethod(Boolean.getBoolean("hundred.permissionRestart")?"singleRestore":"single",net.minecraft.server.MinecraftServer.class).invoke(null,server);
                    singleDone=true;
                }catch(Throwable ex){ex.printStackTrace();singleFailed=true;}
            });
        }
        if(singleFailed||(singleDone&&ticks>=180)||ticks>1200){
            int base=dev.xkmc.l2hostility.init.registrate.LHMiscs.PLAYER.type().getOrCreate(mc.player).getLevelEditor(mc.player).getBase();
            boolean ok=singleDone&&!singleFailed&&base==80;
            System.out.println("HUNDRED_CLIENT "+(ok?"PASS":"FAIL")+" integrated permissions; native synced base="+base+" ticks="+ticks);
            Screenshot.grab(mc.gameDirectory,"single-permissions.png",mc.getMainRenderTarget(),m->{});mc.stop();
        }
    }
    private void accessories(Minecraft mc){
        var items=net.minecraft.core.registries.BuiltInRegistries.ITEM.stream()
                .filter(net.guzhenren.malice.DisabledAccessories::isDisabled).toList();
        boolean caps=items.stream().allMatch(i->top.theillusivec4.curios.api.CuriosApi.getCurio(new net.minecraft.world.item.ItemStack(i)).isEmpty());
        net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.level.enabledFeatures(),true,mc.level.registryAccess());
        boolean hidden=net.minecraft.world.item.CreativeModeTabs.allTabs().stream().allMatch(t->
            java.util.stream.Stream.concat(t.getDisplayItems().stream(),t.getSearchTabDisplayItems().stream())
                .noneMatch(s->net.guzhenren.malice.DisabledAccessories.isDisabled(s.getItem())));
        var sample=new net.minecraft.world.item.ItemStack(items.get(0));
        boolean tooltip=sample.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(mc.level),mc.player,net.minecraft.world.item.TooltipFlag.NORMAL)
                .stream().anyMatch(t->t.getString().contains("已由蛊真人恶意适配禁用"));
        System.out.println("HUNDRED_CLIENT "+(items.size()==30&&caps&&hidden&&tooltip?"PASS":"FAIL")
                +" accessories count="+items.size()+" capabilitiesOff="+caps+" creativeAndSearchHidden="+hidden+" disabledTooltip="+tooltip);
    }
    private void bossView(Minecraft mc){
        ticks++;
        if(mc.player.isDeadOrDying()){
            if(ticks%10==0){System.out.println("HUNDRED_CLIENT boss probe requesting real respawn");mc.player.respawn();}
            return;
        }
        mc.setScreen(null);
        net.minecraft.world.entity.Entity boss=null;
        for(var e:mc.level.entitiesForRendering())if(e.hasCustomName()&&e.getCustomName().getString().equals(net.guzhenren.malice.hundred.HundredFinalBoss.NAME)){boss=e;break;}
        if(boss!=null){double dx=boss.getX()-mc.player.getX(),dz=boss.getZ()-mc.player.getZ();mc.player.setYRot((float)(Math.toDegrees(Math.atan2(dz,dx))-90));mc.player.setXRot(0);}
        if(ticks==180){
            try{
                var f=net.minecraft.client.gui.components.BossHealthOverlay.class.getDeclaredField("events");f.setAccessible(true);
                var bars=(java.util.Map<?,?>)f.get(mc.gui.getBossOverlay());
                System.out.println("HUNDRED_CLIENT "+(boss!=null&&bars.size()==2?"PASS":"FAIL")+" real six-rank model present="+(boss!=null)+" bars="+bars.size());
            }catch(Exception e){throw new IllegalStateException(e);}
        }
        if(ticks==200)Screenshot.grab(mc.gameDirectory,"hundred-xuanxizi.png",mc.getMainRenderTarget(),m->{});
        if(ticks>310){System.out.println("HUNDRED_CLIENT boss view completed connected ticks="+ticks+"; alive="+mc.player.isAlive());mc.stop();}
    }
    private void combat(Minecraft mc) {
        ticks++;
        if(Boolean.getBoolean("hundred.buddy")) {
            if(ticks==600){System.out.println("HUNDRED_CLIENT buddy disconnecting for actual-network trial");mc.stop();}
            return;
        }
        if(mc.player.isDeadOrDying()) {
            mc.options.keyUp.setDown(false);mc.options.keyLeft.setDown(false);
            if(ticks%20==0){System.out.println("HUNDRED_CLIENT requesting real respawn");mc.player.respawn();}
            return;
        }
        damaged|=mc.player.getHealth()<mc.player.getMaxHealth();
        net.minecraft.world.entity.LivingEntity target=null;double nearest=Double.MAX_VALUE;
        for(var e:mc.level.entitiesForRendering()) {
            if(e instanceof net.minecraft.world.entity.LivingEntity l&&l.isAlive()&&l.hasCustomName()&&l.getCustomName().getString().equals("HundredCombat")) {
                double d=l.distanceToSqr(mc.player);if(d<nearest){nearest=d;target=l;}
            }
        }
        if(target!=null) {
            mc.setScreen(null);
            double dx=target.getX()-mc.player.getX(),dz=target.getZ()-mc.player.getZ();
            mc.player.setYRot((float)(Math.toDegrees(Math.atan2(dz,dx))-90));mc.player.setXRot(0);
            mc.options.keyUp.setDown(nearest>3);mc.options.keyLeft.setDown(mc.player.horizontalCollision);
            if(nearest<9&&damaged&&mc.player.getAttackStrengthScale(0)>.95&&ticks%12==0) {
                mc.gameMode.attack(mc.player,target);mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            }
        }else {mc.options.keyUp.setDown(false);mc.options.keyLeft.setDown(false);}
        if(ticks%200==0)System.out.println("HUNDRED_CLIENT combat tick="+ticks+" targetDistance="+Math.sqrt(nearest)+" health="+mc.player.getHealth());
        if(ticks==500)Screenshot.grab(mc.gameDirectory,"hundred-combat.png",mc.getMainRenderTarget(),m->{});
        if(ticks>4800){System.out.println("HUNDRED_CLIENT combat timeout");mc.stop();}
    }
}
