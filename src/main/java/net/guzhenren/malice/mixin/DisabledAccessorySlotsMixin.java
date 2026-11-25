package net.guzhenren.malice.mixin;
import com.google.common.collect.*;
import net.guzhenren.malice.DisabledAccessories;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.ItemStack;
import top.theillusivec4.curios.api.SlotContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="top.theillusivec4.curios.mixin.CuriosImplMixinHooks",remap=false)
public abstract class DisabledAccessorySlotsMixin {
    @Inject(method="isStackValid",at=@At("HEAD"),cancellable=true)
    private static void malice$equip(SlotContext slot,ItemStack stack,CallbackInfoReturnable<Boolean> ci){
        if(DisabledAccessories.isDisabled(stack.getItem()))ci.setReturnValue(false);
    }
    @Inject(method="getAttributeModifiers",at=@At("HEAD"),cancellable=true)
    private static void malice$attributes(SlotContext slot,ResourceLocation id,ItemStack stack,CallbackInfoReturnable<Multimap<Holder<Attribute>,AttributeModifier>> ci){
        if(DisabledAccessories.isDisabled(stack.getItem()))ci.setReturnValue(LinkedHashMultimap.create());
    }
}
