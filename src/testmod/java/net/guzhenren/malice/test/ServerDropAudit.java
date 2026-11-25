package net.guzhenren.malice.test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.guzhenren.malice.hundred.HundredSafety;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;

/** Test-only ownership, dimension, nesting and exception regressions. */
public final class ServerDropAudit {
    private ServerDropAudit() {}
    private static int passed;
    private static void check(boolean value,String text){if(!value)throw new AssertionError(text);System.out.println("SERVER_DROP_TEST PASS "+(++passed)+" "+text);}
    private static void diagnostics() {
        AtomicInteger errors=new AtomicInteger();
        var logger=(org.apache.logging.log4j.core.Logger)org.apache.logging.log4j.LogManager.getLogger(net.guzhenren.malice.GuzhenrenMalice.LOGGER.getName());
        var appender=new org.apache.logging.log4j.core.appender.AbstractAppender("ServerTagRegression",null,
                org.apache.logging.log4j.core.layout.PatternLayout.createDefaultLayout(),false,org.apache.logging.log4j.core.config.Property.EMPTY_ARRAY) {
            @Override public void append(org.apache.logging.log4j.core.LogEvent event) {
                if(event.getLevel()==org.apache.logging.log4j.Level.ERROR)errors.incrementAndGet();
            }
        };
        appender.start();logger.addAppender(appender);
        try {
            var method=net.guzhenren.malice.MaliceDiagnostics.class.getDeclaredMethod("reportTagCounts",int.class,int.class,int.class,int.class);
            method.setAccessible(true);
            method.invoke(null,-1,-1,-1,-1);check(errors.get()==2,"missing tier tags and whitelist each log ERROR");
            errors.set(0);method.invoke(null,29,-1,13,104);check(errors.get()==1,"partially missing tier logs ERROR");
            errors.set(0);method.invoke(null,0,0,0,0);check(errors.get()==2,"empty tier tags and whitelist log ERROR");
            errors.set(0);method.invoke(null,29,62,13,104);check(errors.get()==0,"valid tags produce no false ERROR");
        } catch(ReflectiveOperationException ex){throw new IllegalStateException(ex);
        } finally {logger.removeAppender(appender);appender.stop();}
    }
    public static void run(MinecraftServer server) {
        passed=0;
        diagnostics();
        var source=server.overworld();var target=server.getLevel(Level.NETHER);
        if(target==null)throw new IllegalStateException("nether fixture absent");
        var pig=EntityType.PIG.create(source);var natural=EntityType.PIG.create(source);
        pig.moveTo(0,-60,0,0,0);pig.getPersistentData().putUUID(HundredSafety.RAID,UUID.randomUUID());pig.setHealth(0);
        var own=new ItemEntity(source,0,-60,0,new ItemStack(Items.DIAMOND));
        var other=new ItemEntity(target,0,-60,0,new ItemStack(Items.DIAMOND));
        var far=new ItemEntity(source,10,-60,0,new ItemStack(Items.DIAMOND));
        var thrown=new ItemEntity(source,0,-60,0,new ItemStack(Items.DIAMOND));thrown.setThrower(natural);
        try {
            check(!HundredSafety.suppressDrop(source,own),"recent dying source alone cannot claim unrelated items");
            Runnable unrelated=()->{};
            check(HundredSafety.wrapDeferredDrop(unrelated)==unrelated,"unrelated callback remains untouched");
            Runnable delayed=HundredSafety.withLootSource(pig,()->{
                check(HundredSafety.suppressDrop(source,own),"actual source immediate loot suppressed");
                check(!HundredSafety.suppressDrop(target,other),"same coordinates in another dimension preserved");
                check(!HundredSafety.suppressDrop(source,far),"distant same-dimension item preserved");
                check(!HundredSafety.suppressDrop(source,thrown),"player-thrown item preserved");
                check(HundredSafety.withLootSource(natural,()->!HundredSafety.suppressDrop(source,own)),"nested unrelated source masks outer scope");
                check(HundredSafety.suppressDrop(source,own),"nested scope restores outer source");
                return HundredSafety.wrapDeferredDrop(()->{
                    check(HundredSafety.suppressDrop(source,own),"owned delayed loot still suppressed");
                    check(!HundredSafety.suppressDrop(target,other),"owned delayed task cannot suppress another dimension");
                    check(!source.addFreshEntity(own),"actual mixin blocks owned item");
                    check(target.addFreshEntity(other),"actual mixin permits ordinary other-dimension item");
                    HundredSafety.wrapDeferredDrop(()->check(HundredSafety.suppressDrop(source,own),"nested owned delayed task retains source")).run();
                });
            });
            check(!HundredSafety.suppressDrop(source,own),"source scope released after return");
            delayed.run();
            check(!HundredSafety.suppressDrop(source,own),"delayed scope released after return");
            try {HundredSafety.withLootSource(pig,()->{throw new IllegalStateException("fixture");});}
            catch(IllegalStateException expected){}
            check(!HundredSafety.suppressDrop(source,own),"source scope released after exception");
            Runnable failure=HundredSafety.withLootSource(pig,()->HundredSafety.wrapDeferredDrop(()->{throw new IllegalStateException("fixture");}));
            try{failure.run();}catch(IllegalStateException expected){}
            check(!HundredSafety.suppressDrop(source,own),"delayed scope released after exception");
            // Real native scheduler + queue mixin: distinguish unrelated and source-owned work.
            AtomicInteger observed=new AtomicInteger();
            net.guzhenren.GuzhenrenMod.queueServerWork(2,()->{if(!HundredSafety.suppressDrop(source,own))observed.incrementAndGet();});
            HundredSafety.withLootSource(pig,()->{net.guzhenren.GuzhenrenMod.queueServerWork(2,()->{
                if(HundredSafety.suppressDrop(source,own)&&!HundredSafety.suppressDrop(target,other))observed.incrementAndGet();
            });return null;});
            HundredRuntimeTests.after(5,()->{
                check(observed.get()==2,"real native queue preserves ownership and leaves unrelated work alone");
                System.out.println("SERVER_DROP SUMMARY PASS "+passed);
            });
        } finally {pig.discard();natural.discard();own.discard();other.discard();far.discard();thrown.discard();}
    }
}
