package net.guzhenren.malice.test;

import java.util.*;
import net.guzhenren.malice.hundred.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.AABB;

/**
 * Per-id loot audit for every beast in {@link HundredRealms#pool(int)}.
 *
 * <p>The 1.4.2 mode suppressed native death tails with per-class mixins that covered
 * exactly the thirteen pool members of that release. Expanding the pool therefore
 * requires proving, id by id, that a marked beast still drops nothing: the raid ledger
 * and the "no items, no experience" rule both depend on it.
 */
public final class RealmDropTests {
    private RealmDropTests() {}

    private static void check(boolean condition, String message) {
        if(!condition) throw new AssertionError(message);
    }

    public static void run(MinecraftServer server) {prepare(server,false);}
    public static void direct(MinecraftServer server) {prepare(server,true);}
    private static void prepare(MinecraftServer server,boolean direct) {
        int count=0;
        for(int rank=0;rank<5;rank++)for(String ignored:HundredRealms.pool(rank)) {
            int x=400+48*(count%8),z=400+48*(count/8);count++;
            server.overworld().setChunkForced(x>>4,z>>4,true);
            server.overworld().getChunk(x>>4,z>>4);
        }
        // Let persisted item entities finish loading before taking baseline snapshots.
        HundredRuntimeTests.after(40,()->runPrepared(server,direct));
    }
    private static void runPrepared(MinecraftServer server,boolean direct) {
        ServerLevel level=server.overworld();
        HundredState s=HundredState.get(server);
        HundredConfig.UNVALIDATED_TEST_POOL.set(true);
        HundredConfig.ENABLED_BY_DEFAULT.set(true);
        HundredController.command(server,"stop",0);
        check(HundredController.command(server,"start",0)==null,"challenge can start for the loot audit");
        s.clock.setDay(1);
        s.phase=HundredState.Phase.ACTIVE;
        s.dimension=level.dimension().location().toString();
        s.raid=UUID.randomUUID();
        s.challenge=s.raid;

        Map<String,AABB> areas=new LinkedHashMap<>();
        List<String> offenders=new ArrayList<>();
        List<String> missing=new ArrayList<>();
        List<long[]> forced=new ArrayList<>();
        List<UUID> tracked=new ArrayList<>();
        int audited=0;
        try {
            for(int realm=0;realm<5;realm++) {
                for(String id:HundredRealms.pool(realm)) {
                    ResourceLocation key=ResourceLocation.fromNamespaceAndPath("guzhenren",id);
                    EntityType<?> type=BuiltInRegistries.ENTITY_TYPE.get(key);
                    if(type==null) {missing.add(id);continue;}
                    Entity created=type.create(level);
                    if(!(created instanceof Mob mob)) {missing.add(id);created.discard();continue;}
                    double x=400+48*(audited%8),z=400+48*(audited/8);
                    // Keep every audit site loaded: entity queries only see loaded sections.
                    level.setChunkForced(((int)x)>>4,((int)z)>>4,true);
                    forced.add(new long[]{((int)x)>>4,((int)z)>>4});
                    mob.moveTo(x,-60,z,0,0);
                    mob.getPersistentData().putUUID(HundredSafety.RAID,s.raid);
                    mob.getPersistentData().putInt(HundredSafety.ROLE,0);
                    mob.getPersistentData().putInt(HundredSafety.REALM,realm);
                    s.entities.put(mob.getUUID(),new HundredState.Tracked(s.raid,s.dimension));
                    tracked.add(mob.getUUID());
                    if(!level.addFreshEntity(mob)) {missing.add(id);continue;}
                    audited++;
                    AABB area=mob.getBoundingBox().inflate(24);
                    Set<UUID> beforeItems=uuids(level,area);
                    if(direct){mob.setHealth(0);mob.die(level.damageSources().genericKill());}
                    else mob.hurt(level.damageSources().genericKill(),Float.MAX_VALUE);
                    Set<UUID> afterItems=uuids(level,area);
                    List<String> extra=new ArrayList<>();
                    for(UUID uuid:afterItems) if(!beforeItems.contains(uuid)) extra.add(String.valueOf(uuid));
                    List<String> names=new ArrayList<>();
                    for(ItemEntity item:level.getEntitiesOfClass(ItemEntity.class,area))
                        if(!beforeItems.contains(item.getUUID())) names.add(item.getItem().getHoverName().getString()+"x"+item.getItem().getCount());
                    System.out.println("HUNDRED_REALMDROP id="+id+" realm="+realm+" died="+mob.isDeadOrDying()
                            +" immediateDrops="+extra.size()+" items="+names);
                    if(!extra.isEmpty()) offenders.add(id);
                    areas.put(id,area);
                    mob.discard();
                }
            }
        } finally {
            HundredController.command(server,"stop",0);
        }
        check(missing.isEmpty(),"every pool id exists and creates a mob: missing="+missing);
        // Deferred native procedures can queue loot one or more ticks after death.
        Map<String,Set<UUID>> snapshotAreas=new LinkedHashMap<>();
        for(var entry:areas.entrySet()) snapshotAreas.put(entry.getKey(),uuids(level,entry.getValue()));
        System.out.println("HUNDRED_REALMDROP audited="+audited+" immediateOffenders="+offenders);
        HundredRuntimeTests.after(100,()->{
            List<String> late=new ArrayList<>();
            for(var entry:areas.entrySet()) {
                Set<UUID> now=uuids(level,entry.getValue());
                Set<UUID> before=snapshotAreas.get(entry.getKey());
                List<String> fresh=new ArrayList<>();
                for(ItemEntity item:level.getEntitiesOfClass(ItemEntity.class,entry.getValue()))
                    if(!before.contains(item.getUUID()))
                        fresh.add(item.getItem().getHoverName().getString()+"x"+item.getItem().getCount()
                                +"@"+item.blockPosition().toShortString());
                for(ExperienceOrb orb:level.getEntitiesOfClass(ExperienceOrb.class,entry.getValue()))
                    if(!before.contains(orb.getUUID())) fresh.add("xp/"+orb.getValue());
                if(!fresh.isEmpty()) {
                    late.add(entry.getKey());
                    System.out.println("HUNDRED_REALMDROP late id="+entry.getKey()+" items="+fresh);
                }
            }
            // Leave the save exactly as it was found: the audit must not pollute the world
            // that later suites (and real players) load.
            for(long[] chunk:forced) level.setChunkForced((int)chunk[0],(int)chunk[1],false);
            for(UUID uuid:tracked) s.entities.remove(uuid);
            s.challenge=UUID.randomUUID(); s.raid=UUID.randomUUID();
            s.phase=HundredState.Phase.IDLE;
            s.setDirty();
            if(!late.isEmpty()||!offenders.isEmpty()) {
                System.out.println("HUNDRED_REALMDROP SUMMARY FAIL immediate="+offenders+" delayed="+late);
                throw new AssertionError("beasts that leak loot: immediate="+offenders+" delayed="+late);
            }
            System.out.println("HUNDRED_REALMDROP SUMMARY PASS "+areas.size()+" pool ids drop nothing (immediate and +100 ticks)");
        });
    }

    private static Set<UUID> uuids(ServerLevel level,AABB area) {
        Set<UUID> out=new HashSet<>();
        for(ItemEntity item:level.getEntitiesOfClass(ItemEntity.class,area)) out.add(item.getUUID());
        for(ExperienceOrb orb:level.getEntitiesOfClass(ExperienceOrb.class,area)) out.add(orb.getUUID());
        return out;
    }
}
