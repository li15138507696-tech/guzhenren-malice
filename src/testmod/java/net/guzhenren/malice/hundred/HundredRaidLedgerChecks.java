package net.guzhenren.malice.hundred;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

/** Real NBT/SavedData regression; runs without starting a game world. */
public final class HundredRaidLedgerChecks {
    private static final String DIM = "minecraft:overworld";
    private static final UUID TIMED = new UUID(1, 1), BEAST = new UUID(1, 2), BOSS = new UUID(1, 3);
    private static final long DEADLINE = 600;

    public static void main(String[] args) {
        expiryAcrossSave();
        oldRaidsDoNotHoldCapacity();
        legacyAndMalformedRecordsStayConservative();
        System.out.println("HundredRaidLedgerChecks PASS (unloaded expiry, save/load, stale capacity, compatibility)");
    }

    private static void expiryAcrossSave() {
        HundredState state = new HundredState();
        state.phase = HundredState.Phase.ACTIVE;
        state.entities.put(TIMED, new HundredState.Tracked(state.raid, DIM, DEADLINE));
        state.entities.put(BEAST, new HundredState.Tracked(state.raid, DIM));
        state.entities.put(BOSS, new HundredState.Tracked(state.raid, DIM, DEADLINE));
        state.finalBossId = BOSS;
        state.killed = 4;
        state.bossKilled = 1;
        state.lastRewardDay = 3;
        state = HundredState.load(state.save(new CompoundTag(), null), null);
        var tracked = state.entities.get(TIMED);
        check(tracked.minionDeadline() == DEADLINE && state.spawnReservations() == 3, "deadline survives round trip");
        check(!state.timedMinionDue(TIMED, tracked, DEADLINE - 1), "future unloaded minion still counts");
        check(!state.timedMinionDue(BEAST, state.entities.get(BEAST), Long.MAX_VALUE), "regular unloaded beast still counts");
        check(!state.timedMinionDue(BOSS, state.entities.get(BOSS), Long.MAX_VALUE), "boss cannot expire as a minion");
        check(state.retireTimedReservation(TIMED, tracked, DEADLINE), "unloaded timed reservation expires exactly at boundary");
        check(state.spawnReservations() == 2 && !state.current(TIMED) && state.current(BEAST), "rejoining expired minion lacks a current reservation");
        check(state.killed == 4 && state.bossKilled == 1 && state.lastRewardDay == 3 && state.isDirty(), "no kill or reward credit");
        check(!state.retireTimedReservation(TIMED, tracked, DEADLINE + 1), "duplicate release is a no-op");
        state = HundredState.load(state.save(new CompoundTag(), null), null);
        check(!state.current(TIMED) && state.current(BEAST), "retirement persists");
    }

    private static void oldRaidsDoNotHoldCapacity() {
        HundredState state = new HundredState();
        UUID oldRaid = state.raid;
        for (int i = 0; i < 64; i++) state.entities.put(new UUID(2, i), new HundredState.Tracked(oldRaid, DIM, DEADLINE));
        check(state.spawnReservations() == 0, "inactive wave frees logical spawn capacity");
        state = HundredState.load(state.save(new CompoundTag(), null), null);
        state.raid = new UUID(3, 1);
        state.phase = HundredState.Phase.ACTIVE;
        check(state.entities.size() == 64 && state.spawnReservations() == 0, "stale reservations survive only as cleanup records");
        state.entities.put(BEAST, new HundredState.Tracked(state.raid, DIM));
        check(state.spawnReservations() == 1 && state.current(BEAST), "all active live reservations count");
    }

    private static void legacyAndMalformedRecordsStayConservative() {
        for (boolean oldSchema : new boolean[]{true, false}) {
            CompoundTag save = new CompoundTag();
            save.putInt("schema", oldSchema ? 6 : 7);
            save.putString("phase", "ACTIVE");
            UUID raid = new UUID(4, 1);
            save.putUUID("raid", raid);
            CompoundTag row = new CompoundTag();
            row.putUUID("id", TIMED);
            row.putUUID("raid", raid);
            row.putString("dimension", DIM);
            if (oldSchema) row.putLong("minionDeadline", DEADLINE); // Old schemas do not attest that field.
            else row.putInt("minionDeadline", (int)DEADLINE); // Invalid tag type must not unreserve a beast.
            ListTag rows = new ListTag();
            rows.add(row);
            save.put("entities", rows);
            HundredState loaded = HundredState.load(save, null);
            check(loaded.current(TIMED) && loaded.entities.get(TIMED).minionDeadline() == 0, "unknown legacy/malformed deadlines must not expire");
        }
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
