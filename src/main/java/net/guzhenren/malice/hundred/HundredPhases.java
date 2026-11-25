package net.guzhenren.malice.hundred;

/**
 * Pure five-phase rules for the hundred-day raid: phase boundaries, per-phase rank
 * weights and per-phase raid interval.
 *
 * <p>Nothing here reads config, world state, the registry or the clock — the caller
 * supplies the numbers, which keeps every rule offline-testable.
 *
 * <p>This axis is orthogonal to {@link HundredRules#stage(int)}: the stage still drives
 * the L2 level multiplier (six segments), while the phase drives how the quota is split
 * between the five realms and how often a raid happens. The 1.5.0 quota curve
 * ({@link HundredRules#composition}) remains in force whenever phase weights are off.
 */
public final class HundredPhases {
    public static final int COUNT = 5;
    /** Default last day of phases 1..4; day 5 covers 81..100. */
    public static final int[] DEFAULT_LAST_DAYS = {20, 40, 60, 80};
    /** Default rank weights [normal, hundredKing, thousandKing, tenThousandKing, emperor]. */
    public static final int[][] DEFAULT_WEIGHTS = {
            {100, 0, 0, 0, 0},
            {70, 28, 2, 0, 0},
            {45, 35, 15, 5, 0},
            {25, 32, 25, 15, 3},
            {10, 25, 30, 25, 10}
    };
    /** Default raid interval in days per phase: raids get denser as the challenge advances. */
    public static final int[] DEFAULT_INTERVAL_DAYS = {6, 5, 5, 4, 3};

    private HundredPhases() {}

    /** Phase 1..5 for a day in 1..100; {@code lastDays} holds the last day of phases 1..4. */
    public static int phase(int day, int[] lastDays) {
        int d = Math.max(1, Math.min(100, day));
        for (int i = 0; i < COUNT - 1; i++) if (d <= lastDays[i]) return i + 1;
        return COUNT;
    }

    /** Parses "70,28,2,0,0" into five non-negative weights; falls back on any malformed input. */
    public static int[] parse(String text, int[] fallback) {
        if (text == null) return fallback.clone();
        String[] parts = text.split(",");
        if (parts.length != COUNT) return fallback.clone();
        int[] out = new int[COUNT];
        int sum = 0;
        for (int i = 0; i < COUNT; i++) {
            String part = parts[i].trim();
            int value;
            try {
                value = Integer.parseInt(part);
            } catch (NumberFormatException e) {
                return fallback.clone();
            }
            if (value < 0) return fallback.clone();
            out[i] = value;
            sum += value;
        }
        return sum == 0 ? fallback.clone() : out;
    }

    /**
     * Splits {@code total} across the five ranks by weight using the largest-remainder
     * method. Deterministic: a tie always goes to the lower rank, so the same inputs
     * always produce the same formation.
     */
    public static int[] mix(int total, int[] weights) {
        int[] out = new int[COUNT];
        int sum = 0;
        for (int w : weights) sum += Math.max(0, w);
        int n = Math.max(0, total);
        if (sum == 0) {
            out[0] = n;
            return out;
        }
        long[] remainder = new long[COUNT];
        int assigned = 0;
        for (int i = 0; i < COUNT; i++) {
            long exact = (long) n * Math.max(0, weights[i]);
            out[i] = (int) (exact / sum);
            remainder[i] = exact % sum;
            assigned += out[i];
        }
        for (int left = n - assigned; left > 0; left--) {
            int pick = 0;
            long best = -1;
            for (int i = 0; i < COUNT; i++) if (remainder[i] > best) { best = remainder[i]; pick = i; }
            out[pick]++;
            remainder[pick] = -1;
        }
        return out;
    }

    /**
     * Whole-raid rank list: mixed counts in ascending rank order (so the first wave meets
     * the weaker half), then {@code finalExtra} emperors appended for the terminal raid.
     */
    public static int[] plan(int total, int[] weights, int finalExtra) {
        int beasts = Math.max(0, total);
        int extra = Math.max(0, finalExtra);
        int[] counts = mix(beasts, weights);
        int[] plan = new int[beasts + extra];
        int at = 0;
        for (int rank = 0; rank < COUNT; rank++) for (int i = 0; i < counts[rank]; i++) plan[at++] = rank;
        for (int i = 0; i < extra; i++) plan[at++] = 4;
        return plan;
    }

    /** Raid interval in days for a phase 1..5. */
    public static int intervalDays(int phase, int[] days) {
        int p = Math.max(1, Math.min(COUNT, phase));
        return Math.max(1, days[p - 1]);
    }

    /** Human-readable weights, for commands and logs. */
    public static String describe(int[] weights) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < COUNT; i++) {
            if (i > 0) sb.append('/');
            sb.append(Math.max(0, weights[i]));
        }
        return sb.toString();
    }
}
