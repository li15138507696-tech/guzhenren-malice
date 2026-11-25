package net.guzhenren.malice.mixin;
import java.util.*;
import java.util.function.Predicate;
import net.guzhenren.malice.DisabledAccessories;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(targets="dev.xkmc.l2hostility.compat.curios.CurioCompat",remap=false)
public abstract class DisabledAccessoryPresenceMixin {
    @Inject(method={"hasItemInCurio","hasItemInCurioChecked","hasItemInCurioOrSlot"},at=@At("HEAD"),cancellable=true)
    private static void malice$presence(LivingEntity e,Item item,CallbackInfoReturnable<Boolean> ci){
        if(DisabledAccessories.isDisabled(item))ci.setReturnValue(false);
    }
    @Inject(method="getItems",at=@At("RETURN"),cancellable=true)
    private static void malice$list(LivingEntity e,Predicate<ItemStack> predicate,CallbackInfoReturnable<List<ItemStack>> ci){
        var result=new ArrayList<>(ci.getReturnValue());result.removeIf(s->DisabledAccessories.isDisabled(s.getItem()));ci.setReturnValue(result);
    }
}
