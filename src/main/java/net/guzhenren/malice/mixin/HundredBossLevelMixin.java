package net.guzhenren.malice.mixin;
import java.util.*;
import java.util.function.Predicate;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;
@Mixin(value=Level.class,remap=false)
public abstract class HundredBossLevelMixin {
    @Inject(method="getBlockState",at=@At("HEAD"),cancellable=true)
    private void hundred$unloadedBlock(BlockPos p,CallbackInfoReturnable<BlockState> ci){
        if(HundredFinalBoss.scoped()&&!((Level)(Object)this).hasChunkAt(p))ci.setReturnValue(net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState());
    }
    @Inject(method="getFluidState",at=@At("HEAD"),cancellable=true)
    private void hundred$unloadedFluid(BlockPos p,CallbackInfoReturnable<net.minecraft.world.level.material.FluidState> ci){
        if(HundredFinalBoss.scoped()&&!((Level)(Object)this).hasChunkAt(p))ci.setReturnValue(net.minecraft.world.level.material.Fluids.EMPTY.defaultFluidState());
    }
    @Inject(method="setBlock(Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;II)Z",at=@At("HEAD"),cancellable=true)
    private void hundred$write(BlockPos p,BlockState state,int flags,int depth,CallbackInfoReturnable<Boolean> ci){
        if(HundredFinalBoss.scoped())ci.setReturnValue(false);
    }
    @Inject(method="destroyBlock(Lnet/minecraft/core/BlockPos;ZLnet/minecraft/world/entity/Entity;I)Z",at=@At("HEAD"),cancellable=true)
    private void hundred$break(BlockPos p,boolean drops,Entity e,int depth,CallbackInfoReturnable<Boolean> ci){
        if(HundredFinalBoss.scoped())ci.setReturnValue(false);
    }
    @Inject(method="getEntities(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Ljava/util/List;",at=@At("RETURN"),cancellable=true)
    private void hundred$targets(Entity except,AABB box,Predicate<? super Entity> predicate,CallbackInfoReturnable<List<Entity>> ci){
        if(HundredFinalBoss.scoped())ci.setReturnValue(new ArrayList<>(HundredFinalBoss.filter(ci.getReturnValue())));
    }
    @Inject(method="getEntities(Lnet/minecraft/world/level/entity/EntityTypeTest;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;Ljava/util/List;I)V",at=@At("RETURN"))
    private <T extends Entity> void hundred$typedTargets(EntityTypeTest<Entity,T> type,AABB box,Predicate<? super T> predicate,List<? super T> out,int limit,CallbackInfo ci){
        var scope=HundredFinalBoss.scope();if(scope!=null)out.removeIf(e->e instanceof Entity entity&&!HundredFinalBoss.allowed(scope,entity));
    }
}
