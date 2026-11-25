package net.guzhenren.malice.hundred;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

public final class HundredState extends SavedData {
    public enum Phase { IDLE, WARNING, ACTIVE }
    public record Tracked(UUID raid, String dimension) {}
    public HundredClock clock=new HundredClock();
    public boolean defaultsApplied;
    public int lastRewardDay;
    public UUID challenge=UUID.randomUUID(), raid=UUID.randomUUID();
    public Phase phase=Phase.IDLE;
    public long nextRaid=5*HundredRules.DAY, due, attackSequence;
    public int elapsed, absentTicks, warningTicks, wave, spawned, perWave, totalPlanned, killed;
    // Ledger split (schema 5): totalPlanned/killed count beasts only, the terminal boss has
    // its own pair so a raid can never be "complete" through a boss kill alone.
    public int bossPlanned, bossKilled;
    public boolean finalRaid;
    public boolean finalBossExpected, finalBossSpawned, finalBossDefeated;
    public UUID finalBossId;
    public int[] realmPlan=new int[0];
    public String dimension="minecraft:overworld", lastResult="尚未开启";
    public double anchorX,anchorY,anchorZ;
    public final Set<UUID> participants=new LinkedHashSet<>();
    public record Origin(double x,double y,double z) {}
    public final Map<UUID,Origin> origins=new HashMap<>();
    public final Map<UUID,Long> lastAttack=new HashMap<>();
    // Retained across cancellation/restart: unloaded entities remain reserved until discarded on load.
    public final Map<UUID,Tracked> entities=new LinkedHashMap<>();
    public static HundredState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new SavedData.Factory<>(HundredState::new,HundredState::load),"guzhenren_malice_hundred");
    }
    public int liveInRaid() {return (int)entities.values().stream().filter(e->e.raid.equals(raid)).count();}
    public boolean current(UUID id) {return phase==Phase.ACTIVE && entities.containsKey(id) && entities.get(id).raid.equals(raid);}
    public static HundredState load(CompoundTag t,HolderLookup.Provider lookup) {
        HundredState s=new HundredState();
        // Any existing challenge data, including pre-1.2.1 OFF saves, is an explicit saved state.
        s.defaultsApplied=true;
        s.clock=HundredClock.restore(t.getString("status"),t.getLong("ticks"),t.getBoolean("finalStarted"));
        // Old saves start at their current milestone; never backfill historical rewards.
        s.lastRewardDay=t.contains("lastRewardDay")?Math.max(0,Math.min(100,t.getInt("lastRewardDay"))):HundredRules.day(s.clock.ticks())/10*10;
        if(t.hasUUID("challenge"))s.challenge=t.getUUID("challenge");
        if(t.hasUUID("raid"))s.raid=t.getUUID("raid");
        try{s.phase=Phase.valueOf(t.getString("phase"));}catch(IllegalArgumentException e){s.phase=Phase.IDLE;}
        s.nextRaid=Math.max(1,t.getLong("nextRaid"));s.due=t.getLong("due");s.attackSequence=t.getLong("attackSequence");
        s.elapsed=t.getInt("elapsed");s.absentTicks=t.getInt("absentTicks");s.warningTicks=t.getInt("warningTicks");s.wave=t.getInt("wave");
        s.spawned=t.getInt("spawned");s.perWave=t.getInt("perWave");s.totalPlanned=t.getInt("totalPlanned");
        s.killed=t.getInt("killed");s.finalRaid=t.getBoolean("finalRaid");
        // schema 4 folded the terminal boss into totalPlanned; schema 5 keeps a separate pair.
        // Older saves simply start the new counters at zero: any in-flight raid is already
        // cancelled on server start, so there is no ledger to migrate.
        if(t.getInt("schema")>=5){s.bossPlanned=t.getInt("bossPlanned");s.bossKilled=t.getInt("bossKilled");}
        s.realmPlan=t.getIntArray("realmPlan");
        s.finalBossExpected=t.getBoolean("finalBossExpected");s.finalBossSpawned=t.getBoolean("finalBossSpawned");
        s.finalBossDefeated=t.getBoolean("finalBossDefeated");if(t.hasUUID("finalBossId"))s.finalBossId=t.getUUID("finalBossId");
        s.dimension=t.getString("dimension");s.lastResult=t.getString("lastResult");
        s.anchorX=t.getDouble("x");s.anchorY=t.getDouble("y");s.anchorZ=t.getDouble("z");
        for(Tag v:t.getList("participants",Tag.TAG_COMPOUND)) {CompoundTag n=(CompoundTag)v;if(n.hasUUID("id")){
            UUID id=n.getUUID("id");s.participants.add(id);s.origins.put(id,new Origin(n.getDouble("x"),n.getDouble("y"),n.getDouble("z")));
        }}
        for(Tag v:t.getList("lastAttack",Tag.TAG_COMPOUND)) {CompoundTag n=(CompoundTag)v;if(n.hasUUID("id"))s.lastAttack.put(n.getUUID("id"),n.getLong("sequence"));}
        for(Tag v:t.getList("entities",Tag.TAG_COMPOUND)) {CompoundTag n=(CompoundTag)v;if(n.hasUUID("id")&&n.hasUUID("raid"))s.entities.put(n.getUUID("id"),new Tracked(n.getUUID("raid"),n.getString("dimension")));}
        return s;
    }
    @Override public CompoundTag save(CompoundTag t,HolderLookup.Provider lookup) {
        t.putInt("lastRewardDay",lastRewardDay);
        t.putInt("schema",6);t.putBoolean("finalBossExpected",finalBossExpected);t.putBoolean("finalBossSpawned",finalBossSpawned);
        t.putBoolean("finalBossDefeated",finalBossDefeated);if(finalBossId!=null)t.putUUID("finalBossId",finalBossId);t.putIntArray("realmPlan",realmPlan);t.putBoolean("defaultsApplied",defaultsApplied);t.putString("status",clock.status().name());t.putLong("ticks",clock.ticks());t.putBoolean("finalStarted",clock.finalStarted());
        t.putUUID("challenge",challenge);t.putUUID("raid",raid);t.putString("phase",phase.name());
        t.putLong("nextRaid",nextRaid);t.putLong("due",due);t.putLong("attackSequence",attackSequence);
        t.putInt("elapsed",elapsed);t.putInt("absentTicks",absentTicks);t.putInt("warningTicks",warningTicks);t.putInt("wave",wave);t.putInt("spawned",spawned);
        t.putInt("perWave",perWave);t.putInt("totalPlanned",totalPlanned);t.putInt("killed",killed);t.putBoolean("finalRaid",finalRaid);
        t.putInt("bossPlanned",bossPlanned);t.putInt("bossKilled",bossKilled);
        t.putString("dimension",dimension);t.putString("lastResult",lastResult);
        t.putDouble("x",anchorX);t.putDouble("y",anchorY);t.putDouble("z",anchorZ);
        ListTag p=new ListTag();for(UUID id:participants){CompoundTag n=new CompoundTag();n.putUUID("id",id);
            Origin o=origins.getOrDefault(id,new Origin(anchorX,anchorY,anchorZ));n.putDouble("x",o.x);n.putDouble("y",o.y);n.putDouble("z",o.z);p.add(n);}t.put("participants",p);
        ListTag h=new ListTag();lastAttack.forEach((id,seq)->{CompoundTag n=new CompoundTag();n.putUUID("id",id);n.putLong("sequence",seq);h.add(n);});t.put("lastAttack",h);
        ListTag e=new ListTag();entities.forEach((id,v)->{CompoundTag n=new CompoundTag();n.putUUID("id",id);n.putUUID("raid",v.raid);n.putString("dimension",v.dimension);e.add(n);});t.put("entities",e);
        return t;
    }
}
