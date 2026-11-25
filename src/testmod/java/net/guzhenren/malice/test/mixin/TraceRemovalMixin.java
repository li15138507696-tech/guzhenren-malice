package net.guzhenren.malice.test.mixin;

import net.guzhenren.malice.test.HundredTrace;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class TraceRemovalMixin {
    @Inject(method="remove",at=@At("HEAD"),require=1)
    private void hundredTrace(Entity.RemovalReason reason,CallbackInfo ci) {
        HundredTrace.removed((Entity)(Object)this,reason);
    }
}
