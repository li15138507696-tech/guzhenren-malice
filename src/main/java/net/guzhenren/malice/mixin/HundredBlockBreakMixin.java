package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Exact 9.8 native terrain-breaking entry. Natural entities keep the original procedure. */
@Mixin(targets="net.guzhenren.procedures.POHUAIFANGKUAIProcedure",remap=false)
public abstract class HundredBlockBreakMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,require=1)
    private static void hundred$protectBlocks(LevelAccessor level,double x,double y,double z,Entity entity,CallbackInfo ci) {
        if(entity instanceof LivingEntity living&&HundredSafety.marked(living))ci.cancel();
    }
}
