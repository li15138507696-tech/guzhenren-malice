package net.guzhenren.malice.test;

import java.lang.reflect.Method;
import net.guzhenren.malice.hundred.BeastInstinctRules.Point;
import net.guzhenren.malice.hundred.BeastTypes.Medium;
import net.guzhenren.malice.hundred.HundredInstinctGoal;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/** Standalone JVM regression on real Minecraft path classes; does not boot or simulate a world. */
public final class HundredInstinctGeometryChecks {
    private HundredInstinctGeometryChecks() {}

    public static void main(String[] args) throws ReflectiveOperationException {
        Method refuge = access("refugeStep", Medium.class, Point.class, Point.class);
        Method clip = access("clipRetreat", Point.class, Point.class, Point.class, Vec3.class);
        Method route = access("retreatPathWithinLeashes", Path.class, Vec3.class, Vec3.class);
        Point actor = new Point(10.5, -60, .5);
        Point king = new Point(10.5, -60, 12.5);
        Point step = (Point)refuge.invoke(null, Medium.GROUND, actor, king);
        require(step.x() == actor.x() && step.z() > actor.z() && step.z() < king.z(), "retreat toward offset king");
        require(refuge.invoke(null, Medium.GROUND, new Point(10.5, -60, 11), king) == null, "already under king cover");

        Vec3 origin = new Vec3(.5, -60, .5);
        Point edge = (Point)clip.invoke(null, new Point(38.5, -60, .5), new Point(49.5, -60, .5),
                new Point(.5, -60, .5), origin);
        require(edge != null && edge.x() > 38.5 && edge.x() - origin.x < 40, "clip retreat before target border");
        Vec3 nearAnchorThreshold = new Vec3(-57.5, -60, .5);
        require(route(route, origin, origin, 39, 38, 39), "valid native path accepted");
        require(!route(route, origin, origin, 39, 38, 40, 39), "40-block intermediate detour rejected");
        require(!route(route, origin, nearAnchorThreshold, 39, 38, 39), "path over 96-block anchor limit rejected");
        require(!route(route, origin, origin, 40, 38, 39), "40-block path target rejected even with interior nodes");
        Method nativeRange=access("withinNavigationRange",Point.class,Point.class,double.class);
        Point far=new Point(13.5,-60,11.5);
        Point local=(Point)nativeRange.invoke(null,actor,far,4d);
        require(local.x()>actor.x()&&local.z()>actor.z()
                && Math.abs(local.x()-actor.x())+Math.abs(local.z()-actor.z())<=2.500001,
                "deer gets a short retreat within native range while retaining direction");
        require(nativeRange.invoke(null,actor,far,32d)==far,"normal longer-range raid retreat stays unchanged");
        System.out.println("HUNDRED_INSTINCT GEOMETRY PASS (9 native path assertions, no world)");
    }

    private static boolean route(Method method, Vec3 victim, Vec3 anchor, int target, Integer... nodes)
            throws ReflectiveOperationException {
        Path path = new Path(java.util.Arrays.stream(nodes).map(x -> new Node(x,-60,0)).toList(),
                new BlockPos(target,-60,0), true);
        return (boolean)method.invoke(null, path, victim, anchor);
    }

    private static Method access(String name, Class<?>... types) throws ReflectiveOperationException {
        Method method = HundredInstinctGoal.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method;
    }

    private static void require(boolean value, String label) {
        if (!value) throw new AssertionError(label);
    }
}
