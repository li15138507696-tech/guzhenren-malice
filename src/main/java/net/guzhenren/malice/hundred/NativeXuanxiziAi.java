package net.guzhenren.malice.hundred;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelAccessor;

/**
 * Signature-tolerant bridge to the native six-rank Xuanxizi tick.
 *
 * <p>9.8 and 11.22 expose {@code execute(LevelAccessor, double, double, double, Entity)};
 * the 10.4 nested body exposes {@code execute(Entity)}. One source tree is compiled for
 * every variant, so the descriptor is resolved at runtime instead of binding to either
 * version at compile time.
 */
public final class NativeXuanxiziAi {
    private static final String OWNER="net.guzhenren.procedures.XuanxiziShiTiYouXiKeGengXinShiProcedure";
    private static final MethodHandle FIVE=find(MethodType.methodType(void.class,
            LevelAccessor.class,double.class,double.class,double.class,Entity.class));
    private static final MethodHandle ONE=find(MethodType.methodType(void.class,Entity.class));
    private NativeXuanxiziAi(){}
    private static MethodHandle find(MethodType type){
        try{return MethodHandles.publicLookup().findStatic(Class.forName(OWNER),"execute",type);}
        catch(ReflectiveOperationException e){return null;}
    }
    public static void execute5(LevelAccessor level,double x,double y,double z,Entity entity){
        if(FIVE==null)return;
        try{FIVE.invokeExact(level,x,y,z,entity);}
        catch(Throwable t){throw failure(t);}
    }
    public static void execute1(Entity entity){
        if(ONE==null)return;
        try{ONE.invokeExact(entity);}
        catch(Throwable t){throw failure(t);}
    }
    private static RuntimeException failure(Throwable t){
        return t instanceof RuntimeException r?r:new IllegalStateException("native Xuanxizi tick failed",t);
    }
}
