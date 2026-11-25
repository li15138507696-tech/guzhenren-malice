package net.guzhenren.malice.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;

/** These native overrides emit loot after super.die returns, including direct die callers. */
@Mixin(targets={"net.guzhenren.entity.ShiYingSheEntity","net.guzhenren.entity.XunjiejinbaoEntity",
        "net.guzhenren.entity.JinrenwanghuEntity", "net.guzhenren.entity.HuEntity",
        "net.guzhenren.entity.GangjiaguiEntity", "net.guzhenren.entity.KeWenSheEntity",
        "net.guzhenren.entity.LeiGuanTouLangEntity", "net.guzhenren.entity.LeiDianLangEntity",
        "net.guzhenren.entity.LianchenluEntity", "net.guzhenren.entity.ShangjianxuanguiEntity",
        "net.guzhenren.entity.SuHuiSheEntity", "net.guzhenren.entity.DilaoleiguantoulangEntity",
        "net.guzhenren.entity.LiaoyuanhuoxiongEntity", "net.guzhenren.entity.QiebaoxuanyingEntity",
        "net.guzhenren.entity.BumiexuanwuEntity", "net.guzhenren.entity.FengleidianlanghuangEntity",
        "net.guzhenren.entity.XiongshabaihuEntity", "net.guzhenren.entity.HhongtaofuhailingEntity",
        "net.guzhenren.entity.JiFengLveYunDiaoEntity"},remap=false)
public abstract class HundredNativeLootSourceMixin {
    @WrapMethod(method="die")
    private void hundred$nativeDeath(DamageSource damage,Operation<Void> original) {
        HundredSafety.withLootSource((LivingEntity)(Object)this,()->{original.call(damage);return null;});
    }
}
