package net.guzhenren.malice.mixin;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Stop native effect spawn helpers before they request terrain in an unloaded chunk. */
@Mixin(value=EntityType.class,remap=false)
public abstract class HundredBossSpawnMixin {
    @Inject(method="spawn(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/MobSpawnType;)Lnet/minecraft/world/entity/Entity;",at=@At("HEAD"),cancellable=true)
    private void hundred$loaded(ServerLevel l,BlockPos p,MobSpawnType reason,CallbackInfoReturnable<Entity> ci){
        if(HundredFinalBoss.scoped()&&!l.hasChunkAt(p))ci.setReturnValue(null);
    }
}
