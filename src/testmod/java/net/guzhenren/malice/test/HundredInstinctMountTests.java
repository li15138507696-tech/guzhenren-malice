package net.guzhenren.malice.test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.guzhenren.malice.hundred.HundredConfig;
import net.guzhenren.malice.hundred.HundredInstinctGoal;
import net.guzhenren.malice.hundred.HundredInstinctMount;
import net.guzhenren.malice.hundred.HundredState;
import net.guzhenren.malice.hundred.HundredClock;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Disposable test-world fixture for event wiring; never included in the release jar. */
@EventBusSubscriber(modid = "hundred_runtime_tests")
public final class HundredInstinctMountTests {
    private HundredInstinctMountTests() {}

    @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("hundredinstinctmounttest").requires(s -> s.hasPermission(2))
                .executes(ctx -> {
                    run(ctx.getSource().getServer().overworld());
                    return 1;
                }));
    }

    private static void run(ServerLevel level) {
        check(HundredConfig.INSTINCT_NATIVE_WILD.get() && HundredConfig.INSTINCT_OTHER_WILD.get(), "wild defaults enabled");
        List<PathfinderMob> fixtures = new ArrayList<>();
        var state=HundredState.get(level.getServer());
        check(state.clock.status()==HundredClock.Status.OFF,"fixture requires stopped challenge");
        try {
            // Only use this command on a disposable isolated server test world.
            var spawn = level.getSharedSpawnPos();
            level.getChunk(spawn);
            double y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, spawn.getX(), spawn.getZ());
            var zombie = add(level, fixtures, EntityType.ZOMBIE.create(level), spawn.getX() + 3.5, y, spawn.getZ() + .5);
            var cow = add(level, fixtures, EntityType.COW.create(level), spawn.getX() - 3.5, y, spawn.getZ() + .5);
            var wolf = add(level, fixtures, EntityType.WOLF.create(level), spawn.getX() + .5, y, spawn.getZ() + 3.5);
            var deerEntity = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("guzhenren", "lu")).create(level);
            check(deerEntity instanceof PathfinderMob, "native deer is a pathfinder");
            var deer = add(level, fixtures, (PathfinderMob)deerEntity, spawn.getX() + .5, y, spawn.getZ() - 3.5);
            check(!HundredInstinctMount.active(zombie), "wild instinct inactive when challenge stopped");
            check(state.clock.start(), "start fixture challenge");
            check(count(zombie) == 1 && count(wolf) == 1 && count(deer) == 1, "eligible entities mount exactly once");
            check(count(cow) == 0, "cow remains vanilla");
            ((net.minecraft.world.entity.monster.Zombie)zombie).setBaby(true);
            zombie.setTarget(wolf);
            check(zombie.getTarget()==wolf, "baby zombie retains native attack target");
            wolf.setBaby(true);
            wolf.setTarget(zombie);
            check(wolf.getTarget() == null, "native target request cannot make a wild juvenile attack");
            deer.setTarget(zombie);
            check(deer.getTarget() == null, "unprovoked deer cannot acquire a combat target");
            ((TamableAnimal)wolf).setOwnerUUID(UUID.randomUUID());
            wolf.setTarget(zombie);
            check(wolf.getTarget() == zombie, "owner set after mounting lifts instinct target interception");
            wolf.discard();
            check(count(wolf) == 0, "leave event removes wild tactical goal");
            check(state.clock.stop(), "stop fixture challenge");
            check(!HundredInstinctMount.active(deer), "stopping releases existing wild instinct");
        } finally {
            if(state.clock.status()!=HundredClock.Status.OFF)state.clock.stop();
            fixtures.forEach(PathfinderMob::discard);
        }
        System.out.println("HUNDRED_INSTINCT MOUNT TEST PASS");
    }

    private static PathfinderMob add(ServerLevel level, List<PathfinderMob> fixtures, PathfinderMob mob,
                                    double x, double y, double z) {
        check(mob != null, "create fixture");
        fixtures.add(mob);
        mob.moveTo(x,y,z,0,0);
        check(level.addFreshEntity(mob), "add fixture " + mob.getType());
        return mob;
    }

    private static long count(PathfinderMob mob) {
        return mob.goalSelector.getAvailableGoals().stream().filter(g -> g.getGoal() instanceof HundredInstinctGoal).count();
    }

    private static void check(boolean condition, String label) {
        if (!condition) throw new AssertionError(label);
    }
}
