package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.procedures.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;

/** Exact native call sites shared by 9.8/10.4/11.22; never replaces the normal NPC's methods. */
@Mixin(targets="net.guzhenren.entity.XuanxiziliuzhuanEntity",remap=false)
public abstract class HundredFinalBossMixin {
    @WrapMethod(method="hurt")
    private boolean hundred$newCombatEvents(net.minecraft.world.damagesource.DamageSource source,float amount,Operation<Boolean> original){
        var entity=(Entity)(Object)this;
        if(net.guzhenren.malice.hundred.Hundred1122.enabled()&&HundredFinalBoss.isBoss(entity))
            return HundredFinalBoss.call(HundredFinalBoss.of(entity),()->original.call(source,amount));
        return original.call(source,amount);
    }
    @Redirect(method="finalizeSpawn",at=@At(value="INVOKE",target="Lnet/guzhenren/procedures/XuanxiziliuzhuanShiTiChuShiShengChengShiProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V"))
    private void hundred$init(LevelAccessor w,double x,double y,double z,Entity e){
        if(HundredFinalBoss.isBoss(e))HundredFinalBoss.run(new HundredFinalBoss.Scope((Mob)e,e.getPersistentData().getUUID(net.guzhenren.malice.hundred.HundredSafety.RAID),true),
            ()->XuanxiziliuzhuanShiTiChuShiShengChengShiProcedure.execute(w,x,y,z,e));
        else XuanxiziliuzhuanShiTiChuShiShengChengShiProcedure.execute(w,x,y,z,e);
    }
    @Redirect(method="hurt",at=@At(value="INVOKE",target="Lnet/guzhenren/procedures/XuanxiziliuzhuanShiTiShouShangShiProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V"))
    private void hundred$counter(LevelAccessor w,double x,double y,double z,Entity e){
        if(e.level().isClientSide()&&e.getName().getString().equals(HundredFinalBoss.NAME))return;
        HundredFinalBoss.run(HundredFinalBoss.of(e),()->XuanxiziliuzhuanShiTiShouShangShiProcedure.execute(w,x,y,z,e));
    }
    @Redirect(method="baseTick",at=@At(value="INVOKE",target="Lnet/guzhenren/procedures/XuanxiziShiTiYouXiKeGengXinShiProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;)V"),require=0)
    private void hundred$ai(LevelAccessor w,double x,double y,double z,Entity e){
        if(e.level().isClientSide()&&e.getName().getString().equals(HundredFinalBoss.NAME))return;
        HundredFinalBoss.run(HundredFinalBoss.of(e),()->net.guzhenren.malice.hundred.NativeXuanxiziAi.execute5(w,x,y,z,e));
    }
    /** 10.4's nested body only exposes the one-argument tick; both redirects are optional per variant. */
    @Redirect(method="baseTick",at=@At(value="INVOKE",target="Lnet/guzhenren/procedures/XuanxiziShiTiYouXiKeGengXinShiProcedure;execute(Lnet/minecraft/world/entity/Entity;)V"),require=0)
    private void hundred$ai104(Entity e){
        if(e.level().isClientSide()&&e.getName().getString().equals(HundredFinalBoss.NAME))return;
        HundredFinalBoss.run(HundredFinalBoss.of(e),()->net.guzhenren.malice.hundred.NativeXuanxiziAi.execute1(e));
    }
    @Redirect(method="die",at=@At(value="INVOKE",target="Lnet/guzhenren/procedures/XuanxiziliuzhuanShiTiSiWangShiProcedure;execute(Lnet/minecraft/world/level/LevelAccessor;DDDLnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Entity;)V"))
    private void hundred$death(LevelAccessor w,double x,double y,double z,Entity e,Entity source){
        if(!HundredFinalBoss.isBoss(e))XuanxiziliuzhuanShiTiSiWangShiProcedure.execute(w,x,y,z,e,source);
    }
}
