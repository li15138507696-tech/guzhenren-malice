package net.guzhenren.malice.mixin;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.network.GuzhenrenModVariables;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;

/** Actual 9.8 Gongbei's FIRST rank==5 gate rejects its own native rank-six NPC loadout.
 * Accept six only inside the mode boss's spell scope; do not change its real rank or natural Gu. */
@Mixin(targets="net.guzhenren.procedures.GongbeiguwuzhuanYouJiKongQiShiShiTiDeWeiZhiProcedure",remap=false)
public abstract class HundredBossGongbeiMixin {
    @ModifyConstant(method="execute",constant=@Constant(doubleValue=5.0,ordinal=0),require=1)
    private static double hundred$rankGate(double original){
        var c=HundredFinalBoss.scope();
        return c!=null&&c.boss().getData(GuzhenrenModVariables.PLAYER_VARIABLES).zhuanshu==6?6:original;
    }
}
