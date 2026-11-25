package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** One mode progress bar instead of a native boss bar for every horde emperor. */
@Mixin(targets="net.guzhenren.entity.ShanMaiDiYanQuanEntity",remap=false)
public abstract class HundredNativeBossBarMixin {
    @Redirect(method="startSeenByPlayer",at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerBossEvent;addPlayer(Lnet/minecraft/server/level/ServerPlayer;)V"),require=1)
    private void hundred$oneProgressBar(ServerBossEvent bar,ServerPlayer player) {
        if(!HundredSafety.marked((LivingEntity)(Object)this))bar.addPlayer(player);
    }
}
