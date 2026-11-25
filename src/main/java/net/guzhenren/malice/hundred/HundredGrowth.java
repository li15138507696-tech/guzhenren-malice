package net.guzhenren.malice.hundred;

import net.guzhenren.malice.MaliceTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;

public final class HundredGrowth {
    private HundredGrowth() {}
    public static boolean protectedEntity(LivingEntity e) {
        return e.getType().is(MaliceTags.EXCLUDE) && !HundredFinalBoss.isBoss(e)
                || e instanceof OwnableEntity own && own.getOwnerUUID()!=null;
    }
    public static boolean active(LivingEntity e) {
        return e.getServer()!=null && HundredState.get(e.getServer()).clock.growthEnabled();
    }
    public static int target(LivingEntity e,int base,double difficulty) {
        if(!active(e))return Math.max(1,(int)Math.round(base*difficulty));
        var data=e.getPersistentData();
        if(!data.contains("GuzhenrenHundredMultiplier")) {
            int day=HundredRules.day(HundredState.get(e.getServer()).clock.ticks());
            data.putInt("GuzhenrenHundredDay",day);
            data.putDouble("GuzhenrenHundredMultiplier",HundredConfig.multiplier(day));
        }
        // Reinitialization uses this entity's original stage, never the new world day.
        return HundredRules.level(base,difficulty,data.getDouble("GuzhenrenHundredMultiplier"),HundredConfig.LEVEL_CAP.get());
    }
}
