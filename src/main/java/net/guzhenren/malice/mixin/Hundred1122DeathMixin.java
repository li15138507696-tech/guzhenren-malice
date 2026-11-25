package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.malice.hundred.HundredSafety;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** New library death inventory must not add drops or narrative rewards for the mode NPC. */
@Pseudo
@Mixin(targets="com.guzhenrenlibrary.npc.combat.NpcCombatEvents",remap=false)
public abstract class Hundred1122DeathMixin {
    @Inject(method="keepRetaliateOnly",at=@At("HEAD"),cancellable=true)
    private static void hundred$pursuit(net.minecraft.world.entity.Mob mob,CallbackInfo ci){
        if(HundredFinalBoss.isBoss(mob))ci.cancel();
    }
    @Inject(method="onDeath",at=@At(value="INVOKE",target="Lcom/guzhenrenlibrary/npc/combat/NpcInventory;dropOnDeath(J)Lcom/guzhenrenlibrary/npc/combat/NpcInventory$DropResult;"),cancellable=true,require=1)
    private static void hundred$death(LivingDeathEvent event,CallbackInfo ci){
        // Earlier native aggression/projectile bookkeeping still runs.
        if(HundredFinalBoss.isBoss(event.getEntity())&&HundredSafety.marked(event.getEntity()))ci.cancel();
    }
}
