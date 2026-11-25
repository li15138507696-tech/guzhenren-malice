package net.guzhenren.malice.mixin;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(value=ServerLevel.class,remap=false)
public abstract class HundredBossEntityTickMixin {
    @Redirect(method="tickNonPassenger",at=@At(value="INVOKE",target="Lnet/minecraft/world/entity/Entity;tick()V"))
    private void hundred$tick(Entity e){HundredFinalBoss.tickEntity(e);}
}
