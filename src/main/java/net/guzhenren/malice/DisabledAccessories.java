package net.guzhenren.malice;

import java.util.*;
import com.google.gson.JsonElement;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.neoforged.bus.api.*;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.*;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/** Inert, not deleted: only L2Hostility's own wearable items are disabled. */
public final class DisabledAccessories {
    private DisabledAccessories(){}
    public static boolean isDisabled(Item item){
        if(!(item instanceof ICurioItem))return false;
        var id=BuiltInRegistries.ITEM.getKey(item);
        return id!=null&&id.getNamespace().equals("l2hostility");
    }
    public static Map<ResourceLocation,JsonElement> recipes(Map<ResourceLocation,JsonElement> input){
        var filtered=new LinkedHashMap<ResourceLocation,JsonElement>();
        input.forEach((id,json)->{
            boolean blocked=false;
            if(json.isJsonObject()){
                var result=json.getAsJsonObject().get("result");String itemId=null;
                if(result!=null&&result.isJsonPrimitive())itemId=result.getAsString();
                else if(result!=null&&result.isJsonObject()){
                    var r=result.getAsJsonObject();var value=r.has("id")?r.get("id"):r.get("item");
                    if(value!=null&&value.isJsonPrimitive())itemId=value.getAsString();
                }
                var key=itemId==null?null:ResourceLocation.tryParse(itemId);
                if(key!=null)blocked=BuiltInRegistries.ITEM.getOptional(key).map(DisabledAccessories::isDisabled).orElse(false);
            }
            if(!blocked)filtered.put(id,json);
        });
        if(filtered.size()!=input.size())GuzhenrenMalice.LOGGER.info("[恶意饰品禁用] 已移除 {} 个合成配方",input.size()-filtered.size());
        return filtered;
    }
    public static void creative(BuildCreativeModeTabContentsEvent event){
        var stacks=new ArrayList<>(event.getParentEntries());stacks.addAll(event.getSearchEntries());
        for(ItemStack s:stacks)if(isDisabled(s.getItem()))event.remove(s,CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
    }
    @SubscribeEvent(priority=EventPriority.HIGHEST) public static void use(PlayerInteractEvent.RightClickItem event){
        if(isDisabled(event.getItemStack().getItem())){event.setCanceled(true);event.setCancellationResult(InteractionResult.FAIL);}
    }
    @SubscribeEvent public static void tooltip(ItemTooltipEvent event){
        if(isDisabled(event.getItemStack().getItem()))event.getToolTip().add(Component.literal("已由蛊真人恶意适配禁用：无法佩戴或生效，物品数据保留"));
    }
}
