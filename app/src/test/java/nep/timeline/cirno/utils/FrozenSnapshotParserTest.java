package nep.timeline.cirno.utils;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class FrozenSnapshotParserTest {

    private FrozenSnapshotParser.Result parse(String value) {
        return FrozenSnapshotParser.parse(value);
    }

    @Test
    public void nullValue_returnsDefaults() {
        FrozenSnapshotParser.Result r = parse(null);
        assertFalse(r.isFrozen);
        assertEquals("UNKNOWN", r.reason);
        assertEquals(0, r.processCount);
        assertEquals(0, r.frozenCount);
        assertEquals(0, r.compactedCount);
        assertEquals(0L, r.rss);
        assertEquals(0f, r.cpuUsage, 0.0001f);
    }

    @Test
    public void emptyValue_returnsDefaults() {
        FrozenSnapshotParser.Result r = parse("");
        assertFalse(r.isFrozen);
        assertEquals("UNKNOWN", r.reason);
        assertEquals(0, r.processCount);
    }

    @Test
    public void garbageValue_returnsDefaults() {
        FrozenSnapshotParser.Result r = parse("随便什么乱串!!");
        assertFalse(r.isFrozen);
        assertEquals("UNKNOWN", r.reason);
    }

    @Test
    public void v2Frozen_parsesAllFields() {
        FrozenSnapshotParser.Result r = parse("V2(2/3),RSS[1024],CPU[1.50],COMPACTED[1/2]");
        assertTrue(r.isFrozen);
        assertEquals(2, r.frozenCount);
        assertEquals(3, r.processCount);
        assertEquals(1, r.compactedCount);
        assertEquals(1024L, r.rss);
        assertEquals(1.50f, r.cpuUsage, 0.0001f);
    }

    @Test
    public void v2Frozen_withoutCompact() {
        FrozenSnapshotParser.Result r = parse("V2(1/1),RSS[0],CPU[0.00]");
        assertTrue(r.isFrozen);
        assertEquals(1, r.frozenCount);
        assertEquals(1, r.processCount);
        assertEquals(0, r.compactedCount);
    }

    @Test
    public void v2Malformed_noSlash_keepsDefaults() {
        FrozenSnapshotParser.Result r = parse("V2(abc)");
        assertFalse(r.isFrozen);
        assertEquals(0, r.frozenCount);
    }

    @Test
    public void v2OnlyPrefix_notFrozen() {
        FrozenSnapshotParser.Result r = parse("V2(0/2),RSS[64],CPU[0.00]");
        assertFalse(r.isFrozen);
        assertEquals(0, r.frozenCount);
        assertEquals(2, r.processCount);
    }

    @Test
    public void notFrozen_parsesReasonAndCounts() {
        FrozenSnapshotParser.Result r = parse("NOT_FROZEN[VISIBLE],PROCESS_COUNT[2],FROZEN_COUNT[0],RSS[128],CPU[0.25]");
        assertFalse(r.isFrozen);
        assertEquals("VISIBLE", r.reason);
        assertEquals(2, r.processCount);
        assertEquals(0, r.frozenCount);
        assertEquals(128L, r.rss);
        assertEquals(0.25f, r.cpuUsage, 0.0001f);
    }

    @Test
    public void notFrozen_unknownReasonFallback() {
        FrozenSnapshotParser.Result r = parse("NOT_FROZEN[WEIRD],PROCESS_COUNT[1],FROZEN_COUNT[0]");
        assertFalse(r.isFrozen);
        assertEquals("WEIRD", r.reason);
    }

    @Test
    public void notFrozen_missingReasonField() {
        FrozenSnapshotParser.Result r = parse("PROCESS_COUNT[1],FROZEN_COUNT[0]");
        assertFalse(r.isFrozen);
        assertEquals("UNKNOWN", r.reason);
    }

    @Test
    public void hugeNumbers_withinIntRange_parsed() {
        // 注意：rss 字段是 long，但解析走 Integer.parseInt（int 范围），超 int 范围会回退 0
        FrozenSnapshotParser.Result r = parse("NOT_FROZEN[UNKNOWN],PROCESS_COUNT[999999999],FROZEN_COUNT[0],RSS[999999999],CPU[99999.99]");
        assertEquals(999999999L, r.rss);
        assertEquals(99999.99f, r.cpuUsage, 0.01f);
    }

    @Test
    public void spacesAroundValues_trimmed() {
        FrozenSnapshotParser.Result r = parse("V2(2/3), RSS[ 512 ], CPU[ 0.5 ]");
        assertTrue(r.isFrozen);
        assertEquals(512L, r.rss);
        assertEquals(0.5f, r.cpuUsage, 0.0001f);
    }

    @Test
    public void nonNumericRss_fallsBackToZero() {
        FrozenSnapshotParser.Result r = parse("NOT_FROZEN[UNKNOWN],PROCESS_COUNT[1],FROZEN_COUNT[0],RSS[abc]");
        assertEquals(0L, r.rss);
    }
}