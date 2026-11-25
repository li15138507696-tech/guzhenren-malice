package net.guzhenren.malice.hundred;

import java.util.ArrayList;
import java.util.List;

/**
 * Aggregated, per-raid spawn diagnostics.
 *
 * <p>Every rejection in {@link HundredSpawner} used to return a bare {@code false}, so a raid that
 * spawned fewer beasts than planned looked identical in the log and in {@code status} to one that
 * worked. The counters here record <em>why</em> the attempt was dropped, so an operator can tell
 * "the world is roofed over" from "the chunk has no L2 difficulty data" without enabling debug logs.
 *
 * <p>Pure logic on purpose: no Minecraft types, so it is covered by the offline {@code java -ea}
 * tests. Counters are best-effort process-wide state; the server thread is the only writer, and a
 * reset happens at the start of every raid.
 */
public final class SpawnDiagnostics {
    private SpawnDiagnostics() {}

    public enum Reason {
        GATE_OFF("门禁关闭"),
        GLOBAL_CAP("达到全服上限"),
        NO_SLOT("编队已满"),
        BAD_REALM("境界越界"),
        POOL_MISMATCH("池归属不一致"),
        UNKNOWN_TYPE("实体id不存在"),
        NOT_A_MOB("实体不是生物"),
        NO_SITE("找不到安全落点"),
        REJECTED_INIT("初始化被拒绝"),
        NO_CHUNK_DIFFICULTY("区块没有难度数据"),
        TRAITS_REJECTED("词条不合规"),
        ADD_FAILED("加入世界失败"),
        EXCEPTION("生成异常");

        private final String label;

        Reason(String label) { this.label = label; }

        public String label() { return label; }
    }

    private static final int[] COUNTS = new int[Reason.values().length];
    private static int spawned;

    public static void fail(Reason reason) {
        if (reason != null) COUNTS[reason.ordinal()]++;
    }

    public static void recordSpawn() { spawned++; }

    public static void reset() {
        java.util.Arrays.fill(COUNTS, 0);
        spawned = 0;
    }

    public static int count(Reason reason) { return reason == null ? 0 : COUNTS[reason.ordinal()]; }

    public static int totalFailures() {
        int sum = 0;
        for (int c : COUNTS) sum += c;
        return sum;
    }

    public static int spawnedCount() { return spawned; }

    public static boolean empty() { return spawned == 0 && totalFailures() == 0; }

    /** Non-empty reasons, most frequent first; ties keep enum declaration order. */
    public static List<Reason> failures() {
        List<Reason> out = new ArrayList<>();
        for (Reason reason : Reason.values()) if (COUNTS[reason.ordinal()] > 0) out.add(reason);
        out.sort((a, b) -> Integer.compare(COUNTS[b.ordinal()], COUNTS[a.ordinal()]));
        return out;
    }

    /** One line for {@code status} and the raid-end log; empty string when nothing was recorded. */
    public static String line() {
        if (empty()) return "";
        StringBuilder sb = new StringBuilder("生成诊断：成功 ").append(spawned).append(" 只");
        List<Reason> reasons = failures();
        if (reasons.isEmpty()) return sb.append("，无失败").toString();
        sb.append("，失败 ").append(totalFailures()).append(" 次（");
        for (int i = 0; i < reasons.size(); i++) {
            Reason reason = reasons.get(i);
            if (i > 0) sb.append("、");
            sb.append(reason.label()).append(' ').append(COUNTS[reason.ordinal()]);
        }
        return sb.append('）').toString();
    }
}
