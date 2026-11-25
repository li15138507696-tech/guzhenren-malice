package net.guzhenren.malice.mixin;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Transient mode spell effects are discarded on unload, never replayed after a restart. */
@Mixin(value=Entity.class,remap=false)
public abstract class HundredBossChildSaveMixin {
    @Inject(method="shouldBeSaved",at=@At("HEAD"),cancellable=true)
    private void hundred$transient(CallbackInfoReturnable<Boolean> ci){
        if(((Entity)(Object)this).getPersistentData().hasUUID(HundredFinalBoss.CHILD))ci.setReturnValue(false);
    }
}
