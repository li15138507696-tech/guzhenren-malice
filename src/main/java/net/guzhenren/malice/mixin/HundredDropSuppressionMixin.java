package net.guzhenren.malice.mixin;
import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
/**
 * Drops the native loot a marked beast spawns while dying.
 *
 * <p>The per-class die() mixins cancel the tail only for the classes they name; a pool
 * audit found four pool members that still spawn their own items through a death
 * procedure (shi_ying_she 22, xunjiejinbao 39, yao_ya_quan 55, jinrenwanghu 79 stacks).
 * Catching the spawn site covers every such path without touching each entity class.
 * Stacks thrown by a player carry a thrower and are never suppressed.
 */
@Mixin(value=ServerLevel.class,remap=false)
public abstract class HundredDropSuppressionMixin {
    @Inject(method="addFreshEntity",at=@At("HEAD"),cancellable=true,require=1)
    private void hundred$suppressNativeLoot(Entity entity,CallbackInfoReturnable<Boolean> ci){
        if(HundredSafety.suppressDrop((ServerLevel)(Object)this,entity))ci.setReturnValue(false);
    }
}
