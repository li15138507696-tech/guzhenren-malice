package net.guzhenren.malice.mixin;
import net.guzhenren.malice.DisabledAccessories;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.ItemCapability;
import top.theillusivec4.curios.api.CuriosCapability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(value=ItemCapability.class,remap=false)
public abstract class DisabledAccessoryCapabilityMixin {
    @Inject(method="getCapability",at=@At("HEAD"),cancellable=true)
    private void malice$disable(ItemStack stack,Object context,CallbackInfoReturnable<Object> ci){
        if((Object)this==CuriosCapability.ITEM&&DisabledAccessories.isDisabled(stack.getItem()))ci.setReturnValue(null);
    }
}
