package net.guzhenren.malice.test;

import java.util.*;
import com.mojang.authlib.GameProfile;
import net.guzhenren.malice.DisabledAccessories;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.item.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import dev.xkmc.l2hostility.compat.curios.CurioCompat;
import dev.xkmc.l2hostility.content.item.curio.core.CurseCurioItem;
import top.theillusivec4.curios.api.*;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

public final class AccessoryRuntimeTests {
    private static int passed;
    private static void check(boolean ok,String text){if(!ok)throw new AssertionError(text);System.out.println("ACCESSORY_TEST PASS "+(++passed)+" "+text);}
    public static void run(MinecraftServer server){
        passed=0;var p=new FakePlayer(server.overworld(),new GameProfile(UUID.randomUUID(),"CurioDisableTest"));
        var catalogue=new ArrayList<Item>();
        for(Item item:BuiltInRegistries.ITEM)if(BuiltInRegistries.ITEM.getKey(item).getNamespace().equals("l2hostility")&&item instanceof ICurioItem)catalogue.add(item);
        check(catalogue.size()>20,"actual L2Hostility wearable catalogue detected: "+catalogue.size());
        var context=new SlotContext("ring",p,0,false,true);
        for(Item item:catalogue){
            ItemStack stack=new ItemStack(item);String id=BuiltInRegistries.ITEM.getKey(item).toString();
            check(DisabledAccessories.isDisabled(item),"disabled definition "+id);
            check(CuriosApi.getCurio(stack).isEmpty()&&stack.getCapability(CuriosCapability.ITEM)==null,"no Curios capability/tick "+id);
            check(!CuriosApi.isStackValid(context,stack),"cannot equip "+id);
            check(CuriosApi.getAttributeModifiers(context,CuriosApi.getSlotId(context),stack).isEmpty(),"no attribute modifiers "+id);
            check(!CurioCompat.hasItemInCurioOrSlot(p,item)&&!CurioCompat.hasItemInCurioChecked(p,item)&&!CurioCompat.hasItemInCurio(p,item),"not active through L2 presence APIs "+id);
        }
        var inv=CuriosApi.getCuriosInventory(p).orElseThrow();
        var entry=inv.getCurios().entrySet().stream().filter(e->e.getValue().getStacks().getSlots()>0).findFirst().orElseThrow();
        var stored=new ItemStack(catalogue.stream().filter(i->i instanceof CurseCurioItem).findFirst().orElseThrow());
        stored.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("preserve-old-curio"));
        entry.getValue().getStacks().setStackInSlot(0,stored);
        check(!CurioCompat.hasItemInCurio(p,stored.getItem())&&CurseCurioItem.getFromPlayer(p).isEmpty(),"pre-existing worn curse inert");
        check(CurioCompat.getItems(p,s->true).stream().noneMatch(s->DisabledAccessories.isDisabled(s.getItem())),"equipped list excludes disabled items");
        var saved=inv.saveInventory(false);inv.reset();inv.loadInventory(saved);
        check(inv.findFirstCurio(stored.getItem()).isPresent(),"old slot item remains after inventory NBT roundtrip");
        check(inv.findFirstCurio(stored.getItem()).orElseThrow().stack().getHoverName().getString().equals("preserve-old-curio"),"item components retained");
        check(server.getRecipeManager().getRecipes().stream().noneMatch(r->DisabledAccessories.isDisabled(r.value().getResultItem(server.registryAccess()).getItem())),"no loaded recipe produces disabled accessory");
        // Other mods may register a Curios provider without implementing ICurioItem on the item class.
        Item other=BuiltInRegistries.ITEM.stream().filter(i->!BuiltInRegistries.ITEM.getKey(i).getNamespace().equals("l2hostility")&&CuriosApi.getCurio(new ItemStack(i)).isPresent()).findFirst().orElseThrow();
        check(!DisabledAccessories.isDisabled(other)&&CuriosApi.getCurio(new ItemStack(other)).isPresent(),"other mod Curios capability preserved: "+BuiltInRegistries.ITEM.getKey(other));
        check(!DisabledAccessories.isDisabled(dev.xkmc.l2hostility.init.registrate.LHItems.HOSTILITY_ORB.get()),"L2 non-accessory items preserved");
        check(server.getRecipeManager().getRecipes().stream().anyMatch(r->r.value().getResultItem(server.registryAccess()).is(dev.xkmc.l2hostility.init.registrate.LHItems.MIRACLE_INGOT.get())),"ordinary L2 material recipe preserved");
        p.discard();System.out.println("ACCESSORY_TEST SUMMARY PASS "+passed);
    }
}
