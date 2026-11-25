package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The supplied library does not include six-rank Xuanxizi in its generic NPC combat tag. */
@Pseudo
@Mixin(targets="com.guzhenrenlibrary.npc.combat.NpcCombatFilter",remap=false)
public abstract class Hundred1122NpcFilterMixin {
    @Inject(method="accepts(Lnet/minecraft/world/entity/Entity;)Z",at=@At("HEAD"),cancellable=true)
    private static void hundred$boss(Entity e,CallbackInfoReturnable<Boolean> ci){
        if(HundredFinalBoss.isBoss(e))ci.setReturnValue(true);
    }
}
