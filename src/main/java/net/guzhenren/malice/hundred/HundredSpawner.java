package net.guzhenren.malice.hundred;

import net.guzhenren.malice.GuzhenrenMalice;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.event.EventHooks;

public final class HundredSpawner {
    private HundredSpawner() {}
    public static boolean spawn(ServerLevel level,ServerPlayer target,HundredState s,int role) {
        int index=s.wave*s.perWave+s.spawned;
        if(index<0||index>=s.realmPlan.length) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.NO_SLOT);
            return false;
        }
        return spawn(level,target,s,role,s.realmPlan[index]);
    }
    public static boolean spawn(ServerLevel level,ServerPlayer target,HundredState s,int role,int realm) {
        if(HundredSafety.gate()!=null) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.GATE_OFF);
            return false;
        }
        if(s.spawnReservations()>=HundredConfig.GLOBAL_CAP.get()) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.GLOBAL_CAP);
            return false;
        }
        if(realm<0||realm>4) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.BAD_REALM);
            return false;
        }
        var pool=HundredRealms.pool(realm);
        String id=pool.get(level.random.nextInt(pool.size()));
        if(HundredRealms.rank(id)!=realm) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.POOL_MISMATCH);
            return false;
        }
        return spawnType(level,target,s,role,realm,id,false,null,false);
    }
    public static boolean spawnFinalBoss(ServerLevel level,ServerPlayer target,HundredState s) {
        if(!s.finalRaid||!s.finalBossExpected||s.finalBossSpawned)return false;
        return spawnType(level,target,s,2,-1,HundredFinalBoss.ID,true,null,false);
    }
    /**
     * Summoned helper for a rank-4 beast. It carries the raid marker so cleanup and the
     * no-drop rule apply, plus a lifetime so a stalled raid can never keep it forever.
     * It is deliberately NOT counted in the kill ledger.
     */
    public static boolean spawnMinion(ServerLevel level,ServerPlayer target,HundredState s) {
        if(HundredSafety.gate()!=null) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.GATE_OFF);
            return false;
        }
        if(s.spawnReservations()>=HundredConfig.GLOBAL_CAP.get()) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.GLOBAL_CAP);
            return false;
        }
        var pool=HundredRealms.pool(0);
        String id=pool.get(level.random.nextInt(pool.size()));
        return spawnType(level,target,s,0,0,id,false,target,true);
    }
    private static boolean spawnType(ServerLevel level,ServerPlayer target,HundredState s,int role,int realm,String id,boolean boss,
                                     Entity anchor,boolean minion) {
        if(HundredSafety.gate()!=null) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.GATE_OFF);
            return false;
        }
        if(s.spawnReservations()>=HundredConfig.GLOBAL_CAP.get()) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.GLOBAL_CAP);
            return false;
        }
        EntityType<?> type=BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("guzhenren",id));
        if(type==null) {
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.UNKNOWN_TYPE);
            return false;
        }
        Entity created=type.create(level);
        if(!(created instanceof Mob mob)) {
            if(created!=null)created.discard();
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.NOT_A_MOB);
            return false;
        }
        // Summons appear beside their summoner; raid waves stay 32-64 blocks from the player.
        Entity around=minion&&anchor!=null?anchor:target;
        double near=minion?2:32, spread=minion?6:32, far=minion?10:64;
        // Never let failed attempts or discarded entities invoke death procedures.
        try {
            for(int attempt=0;attempt<12;attempt++) {
                double a=level.random.nextDouble()*Math.PI*2, r=near+level.random.nextDouble()*spread;
                int x=(int)Math.floor(around.getX()+Math.cos(a)*r),z=(int)Math.floor(around.getZ()+Math.sin(a)*r);
                if(!level.hasChunk(x>>4,z>>4))continue;
                int y=level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
                BlockPos pos=new BlockPos(x,y,z);
                if(Math.abs(y-target.getY())>16||!level.isPositionEntityTicking(pos)
                        ||!level.getWorldBorder().isWithinBounds(pos)||!level.canSeeSky(pos))continue;
                mob.moveTo(x+.5,y,z+.5,level.random.nextFloat()*360,0);
                // The chosen column centre/height can lie outside the sampled radial distance.
                // Check the final position, including height, before any initialization or reservation.
                if(target.distanceToSqr(mob)<near*near || target.distanceToSqr(mob)>far*far)continue;
                if(!safe(level,mob,pos))continue;
                boolean crowded=level.players().stream().anyMatch(p->p.distanceToSqr(mob)<(minion?4*4:32*32));
                if(crowded)continue;
                mob.getPersistentData().putUUID(HundredSafety.RAID,s.raid);
                mob.getPersistentData().putUUID("GuzhenrenHundredChallenge",s.challenge);
                mob.getPersistentData().putInt(HundredSafety.ROLE,role);
                if(boss)mob.getPersistentData().putBoolean(HundredFinalBoss.BOSS,true);
                else mob.getPersistentData().putInt(HundredSafety.REALM,realm);
                long minionDeadline=0;
                if(minion) {
                    long lifetime=HundredConfig.minionLifetime();
                    minionDeadline=level.getServer().overworld().getGameTime()+lifetime;
                    mob.getPersistentData().putBoolean(HundredSafety.MINION,true);
                    mob.getPersistentData().putLong(HundredSafety.MINION_UNTIL,
                            level.getGameTime()+lifetime);
                }
                // Mark and reserve BEFORE finalizeSpawn/EntityJoin callbacks.
                s.entities.put(mob.getUUID(),new HundredState.Tracked(s.raid,s.dimension,minionDeadline));s.setDirty();
                HundredSafety.prepare(mob,HundredSafety.holder().getOrCreate(mob));
                EventHooks.finalizeMobSpawn(mob,level,level.getCurrentDifficultyAt(pos),MobSpawnType.EVENT,null);
                if(mob.isRemoved()||mob.isSpawnCancelled()||HundredGrowth.protectedEntity(mob)||!safe(level,mob,pos)) {
                    s.entities.remove(mob.getUUID());mob.discard();
                    SpawnDiagnostics.fail(SpawnDiagnostics.Reason.REJECTED_INIT);
                    return false;
                }
                if(boss){HundredFinalBoss.applyNativeHealth(mob,target);Hundred1122.installLoadout(mob);}
                var cap=HundredSafety.holder().getOrCreate(mob);
                if(!cap.isInitialized()) {
                    var chunk=dev.xkmc.l2hostility.content.capability.chunk.ChunkDifficulty.at(level,pos);
                    if(chunk.isEmpty()){
                        s.entities.remove(mob.getUUID());mob.discard();
                        SpawnDiagnostics.fail(SpawnDiagnostics.Reason.NO_CHUNK_DIFFICULTY);
                        return false;
                    }
                    cap.init(level,mob,chunk.get());
                }
                if(!HundredSafety.traitsSafe(mob,cap)) {
                    s.entities.remove(mob.getUUID());mob.discard();
                    SpawnDiagnostics.fail(SpawnDiagnostics.Reason.TRAITS_REJECTED);
                    return false;
                }
                mob.setPersistenceRequired();
                String name=boss?HundredFinalBoss.NAME
                        :HundredRealms.name(realm)+" · "+type.getDescription().getString()
                        +(role>=2?(s.finalRaid?" · 终局首领":" · 兽潮首领"):minion?" · 召唤":"");
                mob.setCustomName(Component.literal(name));
                if(!level.addFreshEntity(mob)) {
                    s.entities.remove(mob.getUUID());mob.discard();
                    SpawnDiagnostics.fail(SpawnDiagnostics.Reason.ADD_FAILED);
                    return false;
                }
                mob.setHealth(mob.getMaxHealth());mob.setTarget(target);
                RealmProfile.install(mob);
                if(boss){s.finalBossSpawned=true;s.finalBossId=mob.getUUID();s.setDirty();}
                SpawnDiagnostics.recordSpawn();
                return true;
            }
            // The 12 attempts all landed on unloaded chunks, roofed columns, crowded or unsafe spots.
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.NO_SITE);
        }catch(RuntimeException ex) {
            s.entities.remove(mob.getUUID());
            SpawnDiagnostics.fail(SpawnDiagnostics.Reason.EXCEPTION);
            GuzhenrenMalice.LOGGER.error("[百天兽潮] 安全生成失败: {}",id,ex);
        }
        mob.discard();return false;
    }
    private static boolean safe(ServerLevel level,Mob mob,BlockPos pos) {
        var box=mob.getBoundingBox();
        // Check every touched chunk before noCollision/getBlockState can request one.
        int minX=(int)Math.floor(box.minX-1),maxX=(int)Math.floor(box.maxX+1);
        int minZ=(int)Math.floor(box.minZ-1),maxZ=(int)Math.floor(box.maxZ+1);
        for(int x=minX>>4;x<=maxX>>4;x++)for(int z=minZ>>4;z<=maxZ>>4;z++)if(!level.hasChunk(x,z))return false;
        if(!level.getBlockState(pos.below()).isCollisionShapeFullBlock(level,pos.below())
                ||!level.getFluidState(pos.below()).isEmpty()
                ||!level.getFluidState(pos).isEmpty()||!level.noCollision(mob,box.inflate(.15,0,.15)))return false;
        for(BlockPos p:BlockPos.betweenClosed(new BlockPos(minX,pos.getY(),minZ),
                new BlockPos(maxX,pos.getY()+(int)Math.ceil(mob.getBbHeight()),maxZ))) {
            if(!level.getFluidState(p).isEmpty()||level.getBlockEntity(p)!=null)return false;
        }
        // Open-air only: never spawn inside roofed rooms. Existing open courtyards are allowed.
        return level.canSeeSky(pos.above((int)Math.ceil(mob.getBbHeight())));
    }
}
