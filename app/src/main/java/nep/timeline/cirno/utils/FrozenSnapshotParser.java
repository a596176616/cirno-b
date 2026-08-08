package nep.timeline.cirno.utils;

/**
 * 冻结状态字符串解析器。
 * 从 PackageUtils 原样搬移（纯搬移，逻辑零变化），使解析逻辑可被 JVM 单元测试覆盖。
 */
public class FrozenSnapshotParser {
    public static final class Result {
        public boolean isFrozen;
        public String reason = "UNKNOWN";
        public int processCount;
        public int frozenCount;
        public int compactedCount;
        public long rss;
        public float cpuUsage;
    }

    public static Result parse(String value) {
        Result snapshot = new Result();
        if (value == null || value.isEmpty()) {
            return snapshot;
        }
        snapshot.rss = parseIntBetween(value, "RSS[", "]", 0);
        snapshot.cpuUsage = parseFloatBetween(value, "CPU[", "]", 0f);
        if (value.startsWith("V2(")) {
            int slash = value.indexOf('/');
            int close = value.indexOf(')');
            if (slash > 3 && close > slash) {
                snapshot.frozenCount = parseIntSafe(value.substring(3, slash), 0);
                snapshot.processCount = parseIntSafe(value.substring(slash + 1, close), 0);
            }
            snapshot.isFrozen = snapshot.frozenCount > 0;
            snapshot.compactedCount = parseIntBetween(value, "COMPACTED[", "/", 0);
            // snapshot.freedKb = parseIntBetween(value, "FREED[", "]", 0); // removed
            return snapshot;
        }

        snapshot.isFrozen = false;
        snapshot.reason = parseStringBetween(value, "NOT_FROZEN[", "]", "UNKNOWN");
        snapshot.processCount = parseIntBetween(value, "PROCESS_COUNT[", "]", 0);
        snapshot.frozenCount = parseIntBetween(value, "FROZEN_COUNT[", "]", 0);
        return snapshot;
    }

    private static String parseStringBetween(String source, String start, String end, String fallback) {
        int i = source.indexOf(start);
        if (i < 0) {
            return fallback;
        }
        int j = source.indexOf(end, i + start.length());
        if (j < 0) {
            return fallback;
        }
        return source.substring(i + start.length(), j);
    }

    private static int parseIntBetween(String source, String start, String end, int fallback) {
        String v = parseStringBetween(source, start, end, null);
        if (v == null) {
            return fallback;
        }
        return parseIntSafe(v, fallback);
    }

    private static int parseIntSafe(String value, int fallback) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ignored) {
        }
        return fallback;
    }

    private static float parseFloatBetween(String source, String start, String end, float fallback) {
        String v = parseStringBetween(source, start, end, null);
        if (v == null) {
            return fallback;
        }
        try {
            return Float.parseFloat(v.trim());
        } catch (NumberFormatException ignored) {
        }
        return fallback;
    }
}
