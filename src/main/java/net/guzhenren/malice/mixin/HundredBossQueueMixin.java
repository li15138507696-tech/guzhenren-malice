package net.guzhenren.malice.mixin;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.malice.hundred.HundredSafety;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="net.guzhenren.GuzhenrenMod",remap=false)
public abstract class HundredBossQueueMixin {
    @Inject(method="queueServerWork",at=@At("HEAD"),cancellable=true)
    private static void hundred$queue(int delay,Runnable action,CallbackInfo ci){
        if(HundredFinalBoss.enqueue(delay,action))ci.cancel();
    }
    /**
     * Tags work queued right after a marked beast died, so the loot it spawns later can be
     * dropped even though the corpse is already gone. Only the death site is affected, so
     * unrelated deferred work still runs untouched.
     */
    @ModifyVariable(method="queueServerWork",at=@At("HEAD"),argsOnly=true)
    private static Runnable hundred$tagDeferred(Runnable action){
        return HundredSafety.wrapDeferredDrop(action);
    }
}
