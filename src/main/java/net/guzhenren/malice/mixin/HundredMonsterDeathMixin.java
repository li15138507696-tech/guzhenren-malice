package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 9.8-specific: keep super.die, suppress only the native direct-drop tail for mode mobs. */
@Mixin(targets={"net.guzhenren.entity.HuiLangEntity","net.guzhenren.entity.XiongEntity",
        "net.guzhenren.entity.HuiXiongEntity","net.guzhenren.entity.HongXiongEntity","net.guzhenren.entity.TuLangEntity"},remap=false)
public abstract class HundredMonsterDeathMixin {
    @Inject(method="die",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/monster/Monster;die(Lnet/minecraft/world/damagesource/DamageSource;)V",shift=At.Shift.AFTER),cancellable=true,require=1)
    private void hundred$nativeDrops(DamageSource source,CallbackInfo ci) {
        if(HundredSafety.marked((LivingEntity)(Object)this))ci.cancel();
    }
}
