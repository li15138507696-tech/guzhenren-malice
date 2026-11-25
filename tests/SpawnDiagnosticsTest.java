public final class SpawnDiagnosticsTest {
    public static void main(String[] args) {
        eq(0, net.guzhenren.malice.hundred.SpawnDiagnostics.totalFailures(), "starts empty");
        check(net.guzhenren.malice.hundred.SpawnDiagnostics.empty(), "empty() true before any record");
        eq("", net.guzhenren.malice.hundred.SpawnDiagnostics.line(), "line() blank when nothing recorded");

        net.guzhenren.malice.hundred.SpawnDiagnostics.recordSpawn();
        net.guzhenren.malice.hundred.SpawnDiagnostics.recordSpawn();
        check(!net.guzhenren.malice.hundred.SpawnDiagnostics.empty(), "spawns alone are recorded");
        eq(2, net.guzhenren.malice.hundred.SpawnDiagnostics.spawnedCount(), "spawn counter");
        eq("生成诊断：成功 2 只，无失败", net.guzhenren.malice.hundred.SpawnDiagnostics.line(), "clean line lists spawns only");

        net.guzhenren.malice.hundred.SpawnDiagnostics.fail(net.guzhenren.malice.hundred.SpawnDiagnostics.Reason.NO_SITE);
        net.guzhenren.malice.hundred.SpawnDiagnostics.fail(net.guzhenren.malice.hundred.SpawnDiagnostics.Reason.NO_SITE);
        net.guzhenren.malice.hundred.SpawnDiagnostics.fail(net.guzhenren.malice.hundred.SpawnDiagnostics.Reason.NO_CHUNK_DIFFICULTY);
        eq(2, net.guzhenren.malice.hundred.SpawnDiagnostics.count(
                net.guzhenren.malice.hundred.SpawnDiagnostics.Reason.NO_SITE), "per-reason counter");
        eq(3, net.guzhenren.malice.hundred.SpawnDiagnostics.totalFailures(), "failure total");
        eq(2, net.guzhenren.malice.hundred.SpawnDiagnostics.failures().size(), "only recorded reasons listed");
        // Most frequent reason first: the line is read by humans scanning for the dominant cause.
        eq(net.guzhenren.malice.hundred.SpawnDiagnostics.Reason.NO_SITE,
                net.guzhenren.malice.hundred.SpawnDiagnostics.failures().get(0), "sorted by count");
        eq("生成诊断：成功 2 只，失败 3 次（找不到安全落点 2、区块没有难度数据 1）",
                net.guzhenren.malice.hundred.SpawnDiagnostics.line(), "full line");
        check(net.guzhenren.malice.hundred.SpawnDiagnostics.line().indexOf('；') < 0, "line never contains the separator used by lastResult");

        net.guzhenren.malice.hundred.SpawnDiagnostics.reset();
        eq(0, net.guzhenren.malice.hundred.SpawnDiagnostics.totalFailures(), "reset clears failures");
        eq(0, net.guzhenren.malice.hundred.SpawnDiagnostics.spawnedCount(), "reset clears spawns");
        check(net.guzhenren.malice.hundred.SpawnDiagnostics.empty(), "empty() true after reset");

        // Every reason must carry a non-blank label; status/log text is the only operator-facing surface.
        for (net.guzhenren.malice.hundred.SpawnDiagnostics.Reason reason : net.guzhenren.malice.hundred.SpawnDiagnostics.Reason.values()) {
            check(reason.label() != null && !reason.label().isBlank(), "label for " + reason);
        }
        net.guzhenren.malice.hundred.SpawnDiagnostics.fail(null);
        eq(0, net.guzhenren.malice.hundred.SpawnDiagnostics.totalFailures(), "null reason ignored");

        System.out.println("SpawnDiagnosticsTest PASS");
    }
    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
    }
    private static void eq(Object expected, Object actual, String what) {
        if (expected == null ? actual != null : !expected.equals(actual))
            throw new AssertionError(what + ": expected " + expected + " but was " + actual);
    }
}
