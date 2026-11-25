package net.guzhenren.malice.mixin;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.world.entity.*;
import net.minecraft.world.effect.MobEffectInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(value=LivingEntity.class,remap=false)
public abstract class HundredBossEffectsMixin {
    @Inject(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
    private void hundred$effectGuard(MobEffectInstance effect,Entity source,CallbackInfoReturnable<Boolean> ci){
        if(!HundredFinalBoss.mayAddEffect((LivingEntity)(Object)this,effect))ci.setReturnValue(false);
    }
    @Inject(method="addEffect(Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)Z",at=@At("RETURN"))
    private void hundred$effectOwner(MobEffectInstance effect,Entity source,CallbackInfoReturnable<Boolean> ci){
        HundredFinalBoss.effectAdded((LivingEntity)(Object)this,effect,ci.getReturnValue());
    }
    @Redirect(method="tickEffects",at=@At(value="INVOKE",target="Lnet/minecraft/world/effect/MobEffectInstance;tick(Lnet/minecraft/world/entity/LivingEntity;Ljava/lang/Runnable;)Z"))
    private boolean hundred$effectTick(MobEffectInstance effect,LivingEntity e,Runnable changed){return HundredFinalBoss.tickEffect(effect,e,changed);}
}
