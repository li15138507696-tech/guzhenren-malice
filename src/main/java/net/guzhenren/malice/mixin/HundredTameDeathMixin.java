package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets={"net.guzhenren.entity.TuQuanEntity","net.guzhenren.entity.DianLangEntity",
        "net.guzhenren.entity.DianXiongEntity","net.guzhenren.entity.YanXuQuanEntity",
        "net.guzhenren.entity.YaoYaQuanEntity","net.guzhenren.entity.YueAoYanQuanEntity",
        "net.guzhenren.entity.ShanMaiDiYanQuanEntity","net.guzhenren.entity.BaoEntity"},remap=false)
public abstract class HundredTameDeathMixin {
    @Inject(method="die",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/TamableAnimal;die(Lnet/minecraft/world/damagesource/DamageSource;)V",shift=At.Shift.AFTER),cancellable=true,require=1)
    private void hundred$nativeDrops(DamageSource source,CallbackInfo ci) {
        if(HundredSafety.marked((LivingEntity)(Object)this))ci.cancel();
    }
}
