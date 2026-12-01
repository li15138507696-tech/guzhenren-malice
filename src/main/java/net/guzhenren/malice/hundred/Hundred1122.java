package net.guzhenren.malice.hundred;

import java.lang.reflect.Method;
import net.guzhenren.malice.GuzhenrenVersion;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandlerModifiable;

/** NPC caster bridge shared by 11.22 and the sect update. */
public final class Hundred1122 {
    private Hundred1122() {}
    private static final class Api {
        static final Class<?> CASTER;
        static final Method OWNER, CAST, INVENTORY, HANDLER, GOAL;
        static {
            try {
                CASTER=Class.forName("com.guzhenrenlibrary.npc.combat.NpcGuCaster");
                OWNER=CASTER.getMethod("owner");
                CAST=CASTER.getMethod("useActualGu",Mob.class,ItemStack.class);
                INVENTORY=Class.forName("com.guzhenrenlibrary.npc.combat.NpcCombat").getMethod("inventory",Mob.class);
                GOAL=Class.forName("com.guzhenrenlibrary.npc.combat.NpcCombat").getMethod("goal",Mob.class);
                HANDLER=Class.forName("com.guzhenrenlibrary.npc.combat.NpcInventory").getMethod("handler");
            } catch(ReflectiveOperationException e){throw new ExceptionInInitializerError(e);}
        }
    }
    public static boolean enabled(){
        var version=GuzhenrenVersion.detect();
        return version==GuzhenrenVersion.V1122||version==GuzhenrenVersion.VSECT;
    }
    public static Entity owner(Entity entity){
        if(!enabled()||!Api.CASTER.isInstance(entity))return entity;
        try{return (Entity)Api.OWNER.invoke(entity);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("11.22 NPC caster owner",e);}
    }
    public static Object cast(Mob mob,ItemStack stack){
        if(!enabled())throw new IllegalStateException("11.22 bridge on another base mod");
        try{return Api.CAST.invoke(null,mob,stack);}
        catch(ReflectiveOperationException e){throw new IllegalStateException("11.22 native Gu cast",e);}
    }
    public static IItemHandlerModifiable inventory(Mob mob){
        try{return (IItemHandlerModifiable)Api.HANDLER.invoke(Api.INVENTORY.invoke(null,mob));}
        catch(ReflectiveOperationException e){throw new IllegalStateException("11.22 NPC inventory",e);}
    }
    public static boolean hasCombatGoal(Mob mob){
        try{return Api.GOAL.invoke(null,mob)!=null;}
        catch(ReflectiveOperationException e){throw new IllegalStateException("11.22 NPC combat goal",e);}
    }
    public static void installLoadout(Mob boss){
        if(!enabled()||!HundredFinalBoss.isBoss(boss))return;
        var source=boss.getCapability(Capabilities.ItemHandler.ENTITY);
        if(source==null||source.getSlots()<7)throw new IllegalStateException("Native six-Gu loadout missing");
        var target=inventory(boss);
        for(int i=0;i<target.getSlots();i++)target.setStackInSlot(i,ItemStack.EMPTY);
        for(int i=1;i<=6;i++){
            if(source.getStackInSlot(i).isEmpty())throw new IllegalStateException("Missing native Gu slot "+i);
            target.setStackInSlot(i-1,source.getStackInSlot(i).copy());
        }
        // Actual CombatLoadout.equipped/ensureEquipped contract; do not roll arbitrary Gu.
        boss.getPersistentData().putBoolean("gzlib_combat_kit",true);
    }
}
