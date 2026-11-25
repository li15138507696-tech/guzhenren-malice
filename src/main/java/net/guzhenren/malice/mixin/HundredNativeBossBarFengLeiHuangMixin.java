package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 同一规则：兽潮中的风雷电狼皇只显示"蛊界百天"进度条，不再叠加本体自带的单体 Boss 血条。
 *
 * <p>1.5.0 把兽皇池从 1 只扩到 6 只，这 6 只全都是 TamableAnimal 系且各自声明了
 * {@code bossInfo}，因此按类逐个拦截是唯一精确的做法：{@code ServerBossEvent} 不持有
 * 归属实体，无法在通用层判断血条属于谁。
 */
@Mixin(targets="net.guzhenren.entity.FengleidianlanghuangEntity",remap=false)
public abstract class HundredNativeBossBarFengLeiHuangMixin {
    @Redirect(method="startSeenByPlayer",at=@At(value="INVOKE",target="Lnet/minecraft/server/level/ServerBossEvent;addPlayer(Lnet/minecraft/server/level/ServerPlayer;)V"),require=1)
    private void hundred$oneProgressBar(ServerBossEvent bar,ServerPlayer player) {
        if(!HundredSafety.marked((LivingEntity)(Object)this))bar.addPlayer(player);
    }
}