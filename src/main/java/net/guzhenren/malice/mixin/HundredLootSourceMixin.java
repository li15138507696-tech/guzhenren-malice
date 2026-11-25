package net.guzhenren.malice.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** Binds native death procedures to the actual entity; restored even on exceptions. */
@Mixin(value=LivingEntity.class,remap=false)
public abstract class HundredLootSourceMixin {
    @WrapMethod(method="hurt")
    private boolean hundred$hurt(DamageSource damage,float amount,Operation<Boolean> original) {
        return HundredSafety.withLootSource((LivingEntity)(Object)this,()->original.call(damage,amount));
    }
    @WrapMethod(method="die")
    private void hundred$die(DamageSource damage,Operation<Void> original) {
        HundredSafety.withLootSource((LivingEntity)(Object)this,()->{original.call(damage);return null;});
    }
}
