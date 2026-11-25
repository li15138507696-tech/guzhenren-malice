package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LevelAccessor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets="net.guzhenren.procedures.HunposiwangProcedure",remap=false)
public abstract class HundredSoulDropMixin {
    @Inject(method="execute",at=@At("HEAD"),cancellable=true,require=1)
    private static void hundred$soulDrops(LevelAccessor world,double x,double y,double z,Entity entity,CallbackInfo ci) {
        if(entity instanceof LivingEntity e && HundredSafety.marked(e))ci.cancel();
    }
}
