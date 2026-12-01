package net.guzhenren.malice.test;

import java.lang.reflect.Method;
import java.util.UUID;
import net.guzhenren.malice.hundred.HundredFinalBoss;
import net.guzhenren.malice.hundred.HundredSafety;
import net.guzhenren.malice.hundred.HundredState;
import net.minecraft.nbt.CompoundTag;

/** Standalone saved-ledger and exact NBT regression; uses real game classes without a world. */
public final class HundredMinionExpiryChecks {
    private static final UUID MINION = new UUID(0, 1), UNLOADED = new UUID(0, 2), OTHER_RAID = new UUID(0, 3);
    private static final String DIM = "minecraft:overworld", OTHER_DIM = "minecraft:the_nether";
    private static final long NOW = 50;

    private HundredMinionExpiryChecks() {}

    public static void main(String[] args) throws ReflectiveOperationException {
        var state = fixture();
        check(state.liveInRaid() == 2, "both reservations count before expiry");
        boolean released = expiry(state, MINION, DIM, tags(state), NOW, true);
        check(released && !state.current(MINION), "expired loaded minion no longer holds the wave reservation");
        check(state.current(UNLOADED) && state.liveInRaid() == 1 && state.isDirty(), "unloaded reservation retained; state dirty");
        check(state.killed == 4 && state.bossKilled == 1 && state.lastRewardDay == 2 && !state.finalBossDefeated,
                "expiry leaves death, reward, and final boss ledgers unchanged");
        check(!expiry(state, MINION, DIM, tags(state), NOW, true), "expiry idempotent");
        var restored = HundredState.load(state.save(new CompoundTag(), null), null);
        check(!restored.current(MINION) && restored.current(UNLOADED), "reservation distinction persists");

        state = fixture();
        reject(state, MINION, DIM, tags(state), NOW - 1, true, "timer not yet due");
        reject(state, MINION, DIM, tags(state), NOW, false, "absent, removed, dying or wrong loaded identity");
        reject(state, MINION, OTHER_DIM, tags(state), NOW, true, "entity dimension differs from the raid");
        var nbt = tags(state);
        nbt.putUUID(HundredSafety.RAID, OTHER_RAID);
        reject(state, MINION, DIM, nbt, NOW, true, "wrong raid marker");
        nbt.putString(HundredSafety.RAID, state.raid.toString());
        reject(state, MINION, DIM, nbt, NOW, true, "raid marker is not a UUID tag");
        nbt = tags(state);
        nbt.putInt(HundredSafety.MINION_UNTIL, (int) NOW);
        reject(state, MINION, DIM, nbt, NOW, true, "timeout tag is not a long");
        nbt.remove(HundredSafety.MINION_UNTIL);
        reject(state, MINION, DIM, nbt, NOW, true, "timeout missing");
        nbt.putLong(HundredSafety.MINION_UNTIL, 0);
        reject(state, MINION, DIM, nbt, NOW, true, "nonpositive expiration");
        nbt = tags(state);
        nbt.putInt(HundredSafety.MINION, 1);
        reject(state, MINION, DIM, nbt, NOW, true, "minion flag is not a boolean byte");
        nbt.remove(HundredSafety.MINION);
        reject(state, MINION, DIM, nbt, NOW, true, "ordinary beast is not a minion");
        nbt = tags(state);
        nbt.putBoolean(HundredFinalBoss.BOSS, true);
        reject(state, MINION, DIM, nbt, NOW, true, "terminal boss tag is not compatible with minion expiry");
        state.finalBossId = MINION;
        reject(state, MINION, DIM, tags(state), NOW, true, "reserved terminal boss ID");
        state.finalBossId = null;
        state.entities.put(MINION, new HundredState.Tracked(state.raid, OTHER_DIM));
        reject(state, MINION, DIM, tags(state), NOW, true, "actual dimension differs from the reservation");
        state.entities.put(MINION, new HundredState.Tracked(OTHER_RAID, DIM));
        reject(state, MINION, DIM, tags(state), NOW, true, "reservation belongs to an old raid");
        state = fixture();
        state.phase = HundredState.Phase.WARNING;
        reject(state, MINION, DIM, tags(state), NOW, true, "inactive raid");
        System.out.println("HundredMinionExpiryChecks PASS (real NBT, saved ledger, expiry and no-credit guards)");
    }

    private static HundredState fixture() {
        var state = new HundredState();
        state.phase = HundredState.Phase.ACTIVE;
        state.entities.put(MINION, new HundredState.Tracked(state.raid, DIM));
        state.entities.put(UNLOADED, new HundredState.Tracked(state.raid, DIM));
        state.killed = 4;
        state.bossKilled = 1;
        state.lastRewardDay = 2;
        return state;
    }

    private static CompoundTag tags(HundredState state) {
        var tags = new CompoundTag();
        tags.putUUID(HundredSafety.RAID, state.raid);
        tags.putBoolean(HundredSafety.MINION, true);
        tags.putLong(HundredSafety.MINION_UNTIL, NOW);
        return tags;
    }

    private static boolean expiry(HundredState state, UUID id, String dimension, CompoundTag tags, long time, boolean loaded)
            throws ReflectiveOperationException {
        Method release;
        try {
            release = HundredState.class.getDeclaredMethod("releaseExpiredMinion", UUID.class, String.class,
                    CompoundTag.class, long.class, boolean.class);
        } catch (NoSuchMethodException baseline) {
            // Baseline expiration discards without a ledger release. Reproduce that retained state.
            return false;
        }
        release.setAccessible(true);
        return (boolean) release.invoke(state, id, dimension, tags, time, loaded);
    }

    private static void reject(HundredState state, UUID id, String dimension, CompoundTag tags, long time,
                               boolean loaded, String message) throws ReflectiveOperationException {
        var before = state.entities.get(id);
        check(!expiry(state, id, dimension, tags, time, loaded) && state.entities.get(id) == before
                && !state.isDirty() && state.killed == 4 && state.bossKilled == 1, message);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
