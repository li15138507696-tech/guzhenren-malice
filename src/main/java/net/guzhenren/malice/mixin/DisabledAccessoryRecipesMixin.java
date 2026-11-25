package net.guzhenren.malice.mixin;
import java.util.Map;
import com.google.gson.JsonElement;
import net.guzhenren.malice.DisabledAccessories;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
@Mixin(value=RecipeManager.class,remap=false)
public abstract class DisabledAccessoryRecipesMixin {
    @ModifyVariable(method="apply(Ljava/util/Map;Lnet/minecraft/server/packs/resources/ResourceManager;Lnet/minecraft/util/profiling/ProfilerFiller;)V",at=@At("HEAD"),argsOnly=true,ordinal=0)
    private Map<ResourceLocation,JsonElement> malice$recipes(Map<ResourceLocation,JsonElement> input){return DisabledAccessories.recipes(input);}
}
