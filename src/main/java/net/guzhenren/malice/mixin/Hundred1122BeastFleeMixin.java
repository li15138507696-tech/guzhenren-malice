package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.malice.hundred.HundredInstinctMount;
import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A siege already has bounded retreat; the library flee goal would clear its valid player target. */
@Pseudo
@Mixin(targets="com.guzhenrenlibrary.npc.combat.NpcBeastFlee",remap=false)
public abstract class Hundred1122BeastFleeMixin {
    @Inject(method="trigger",at=@At("HEAD"),cancellable=true,require=1)
    private static void hundred$raidRetreat(Mob beast,LivingEntity attacker,int victimTier,int attackerTier,
                                            double rawTier,CallbackInfo ci){
        if(beast instanceof net.minecraft.world.entity.PathfinderMob pathfinder&&HundredSafety.marked(beast)
                &&!HundredFinalBoss.isBoss(beast)&&HundredInstinctMount.active(pathfinder))
            ci.cancel();
    }
}
