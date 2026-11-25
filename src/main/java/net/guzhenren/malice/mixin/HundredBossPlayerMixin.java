package net.guzhenren.malice.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;

/** Validate the native target, then run player processing outside the NPC spell scope. */
@Mixin(value=ServerPlayer.class,remap=false)
public abstract class HundredBossPlayerMixin {
    @WrapMethod(method="hurt")
    private boolean hundred$playerHurt(DamageSource source,float amount,Operation<Boolean> original){
        var c=HundredFinalBoss.scope();
        if(c==null)return original.call(source,amount);
        if(!HundredFinalBoss.allowed(c,(ServerPlayer)(Object)this))return false;
        return HundredFinalBoss.playerCall(()->original.call(source,amount));
    }
    @WrapMethod(method="die")
    private void hundred$playerDeath(DamageSource source,Operation<Void> original){
        var c=HundredFinalBoss.scope();
        if(c==null){original.call(source);return;}
        if(HundredFinalBoss.valid(c)&&net.guzhenren.malice.hundred.HundredController.isParticipantIdentity(
                (ServerPlayer)(Object)this,net.guzhenren.malice.hundred.HundredState.get(c.boss().getServer())))
            HundredFinalBoss.playerCall(()->{original.call(source);return true;});
    }
}
