package net.guzhenren.malice.hundred;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.neoforged.neoforge.capabilities.*;
import net.neoforged.neoforge.items.*;

/** Supply only the verified NPC Gu slots; never expose player/story NPC inventories. */
public final class HundredBossInventory {
    private static final Map<Entity,ItemStackHandler> INVENTORIES=Collections.synchronizedMap(new WeakHashMap<>());
    private static final String KEY="GuzhenrenHundredBossGuInventory";
    private HundredBossInventory(){}
    @SuppressWarnings("unchecked") public static void register(RegisterCapabilitiesEvent event){
        EntityType<Mob> type=(EntityType<Mob>)BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("guzhenren",HundredFinalBoss.ID));
        event.registerEntity(Capabilities.ItemHandler.ENTITY,type,(e,ctx)->{
            if(!HundredFinalBoss.isBoss(e))return null;
            return INVENTORIES.computeIfAbsent(e,key->{
                var owner=new java.lang.ref.WeakReference<Entity>(key);
                var handler=new ItemStackHandler(7){
                    @Override protected void onContentsChanged(int slot){var e=owner.get();if(e!=null)e.getPersistentData().put(KEY,serializeNBT(e.registryAccess()));}
                };
                if(key.getPersistentData().contains(KEY))handler.deserializeNBT(key.registryAccess(),key.getPersistentData().getCompound(KEY));
                return handler;
            });
        });
    }
}
