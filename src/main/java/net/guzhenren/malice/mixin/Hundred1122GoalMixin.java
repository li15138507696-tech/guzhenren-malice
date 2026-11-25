package net.guzhenren.malice.mixin;

import net.guzhenren.malice.hundred.HundredController;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.malice.hundred.HundredState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mode siege targeting replaces generic NPC rank-mercy/flee policy; native casts stay intact. */
@Pseudo
@Mixin(targets="com.guzhenrenlibrary.npc.combat.NpcCombatGoal",remap=false)
public abstract class Hundred1122GoalMixin {
    @Shadow @Final private Mob mob;
    @Inject(method={"canUse","canContinueToUse"},at=@At("HEAD"),cancellable=true)
    private void hundred$engage(CallbackInfoReturnable<Boolean> ci){
        if(!HundredFinalBoss.isBoss(mob))return;
        var target=HundredController.targetFor(mob);
        if(target!=null)mob.setTarget(target);
        ci.setReturnValue(target!=null);
    }
    @Inject(method="findTarget",at=@At("HEAD"),cancellable=true)
    private void hundred$find(CallbackInfoReturnable<LivingEntity> ci){
        if(HundredFinalBoss.isBoss(mob))ci.setReturnValue(HundredController.targetFor(mob));
    }
    @Inject(method="validThreat",at=@At("HEAD"),cancellable=true)
    private void hundred$participant(LivingEntity target,CallbackInfoReturnable<Boolean> ci){
        if(HundredFinalBoss.isBoss(mob))ci.setReturnValue(target instanceof ServerPlayer p
                &&HundredController.isParticipant(p,HundredState.get(mob.getServer())));
    }
    @Inject(method="tickFearFlee",at=@At("HEAD"),cancellable=true)
    private void hundred$noRetreat(CallbackInfoReturnable<Boolean> ci){
        if(HundredFinalBoss.isBoss(mob))ci.setReturnValue(false);
    }
}
