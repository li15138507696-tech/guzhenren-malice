package net.guzhenren.malice.test;

import java.util.*;
import java.util.stream.Collectors;
import net.minecraft.world.entity.*;

/** Diagnostic only: records removal causes for explicitly selected test fixtures. */
public final class HundredTrace {
    public static final Set<UUID> IDS=new HashSet<>();
    public static void removed(Entity e,Entity.RemovalReason reason) {
        if(!IDS.remove(e.getUUID()))return;
        String damage=e instanceof LivingEntity l&&l.getLastDamageSource()!=null?l.getLastDamageSource().getMsgId():"none";
        String stack=StackWalker.getInstance().walk(s->s.limit(18).map(Object::toString).collect(Collectors.joining(" <- ")));
        System.out.println("HUNDRED_TRACE remove uuid="+e.getUUID()+" entity="+e.getType()+" reason="+reason+" damage="+damage+" stack="+stack);
    }
}
