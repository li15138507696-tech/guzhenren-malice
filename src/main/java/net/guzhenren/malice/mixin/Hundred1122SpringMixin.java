package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.Hundred1122;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** The new caster proxy transfers effects/stats, but not direct HP writes. Keep native heal maths. */
@Mixin(targets="net.guzhenren.procedures.ChunGuangWuXianGuYouJiKongQiShiShiTiDeWeiZhiProcedure",remap=false)
public abstract class Hundred1122SpringMixin {
    private static LivingEntity recipient(LivingEntity e){
        if(!HundredFinalBoss.scoped())return e;
        Entity owner=Hundred1122.owner(e);
        return owner!=e&&HundredFinalBoss.isBoss(owner)&&owner==HundredFinalBoss.scope().boss()
                ? (LivingEntity)owner:e;
    }
    @Redirect(method="execute",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;getHealth()F"),require=1)
    private static float hundred$read(LivingEntity e){return recipient(e).getHealth();}
    @Redirect(method="execute",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/LivingEntity;setHealth(F)V"),require=1)
    private static void hundred$heal(LivingEntity e,float value){recipient(e).setHealth(value);}
}
