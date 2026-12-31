package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.util.List;

public class ModuleStatsTest {

    @Before
    public void setUp() {
        ModuleStats.resetForTest();
    }

    @Test
    public void recordAccumulatesRunsAndNetCost() {
        ModuleStats.record("蚂蚁庄园", TodayLedger.DONE, 1200L);
        ModuleStats.record("蚂蚁庄园", TodayLedger.DONE, 800L);

        ModuleStats.Stat stat = byName("蚂蚁庄园");
        assertEquals(2, stat.runs);
        assertEquals(2, stat.done);
        assertEquals(2000L, stat.totalMs);
        assertEquals(1200L, stat.maxMs);
        assertEquals(1000L, stat.avgMs());
        assertEquals(0, stat.failPermille());
    }

    @Test
    public void failedAndCancelledRoundsDoNotAddCost() {
        ModuleStats.record("蚂蚁森林", TodayLedger.FAILED, 5000L);
        ModuleStats.record("蚂蚁森林", TodayLedger.CANCELLED, 3000L);
        ModuleStats.record("蚂蚁森林", TodayLedger.DONE, 1000L);

        ModuleStats.Stat stat = byName("蚂蚁森林");
        assertEquals(3, stat.runs);
        assertEquals(1, stat.failed);
        assertEquals(1, stat.cancelled);
        // 中断/失败的一轮没有完整业务，耗时不进累计，避免拉高平均耗时
        assertEquals(1000L, stat.totalMs);
        assertEquals(666, stat.failPermille());
    }

    @Test
    public void snapshotSortsByTotalCostDescending() {
        ModuleStats.record("甲", TodayLedger.DONE, 100L);
        ModuleStats.record("乙", TodayLedger.DONE, 5000L);
        ModuleStats.record("丙", TodayLedger.DONE, 500L);

        List<ModuleStats.Stat> list = ModuleStats.snapshot();
        assertEquals("乙", list.get(0).module);
        assertEquals("丙", list.get(1).module);
        assertEquals("甲", list.get(2).module);
    }

    @Test
    public void restrictedAndRiskAreCountedSeparately() {
        ModuleStats.noteRestricted("蚂蚁新村");
        ModuleStats.noteRestricted("蚂蚁新村");
        ModuleStats.noteRiskControl("蚂蚁新村");

        ModuleStats.Stat stat = byName("蚂蚁新村");
        assertEquals(2, stat.restricted);
        assertEquals(1, stat.risk);
        assertEquals(0, stat.runs);
    }

    @Test
    public void roundSummaryListsTopThreeAndTotals() {
        ModuleStats.record("一", TodayLedger.DONE, 4000L);
        ModuleStats.record("二", TodayLedger.DONE, 3000L);
        ModuleStats.record("三", TodayLedger.DONE, 2000L);
        ModuleStats.record("四", TodayLedger.DONE, 1000L);
        ModuleStats.record("四", TodayLedger.FAILED, 0L);
        ModuleStats.noteRiskControl("四");

        String line = ModuleStats.roundSummary();
        assertTrue(line.startsWith("⏱️本轮耗时TOP："));
        assertTrue(line.contains("一"));
        assertTrue(line.contains("二"));
        assertTrue(line.contains("三"));
        // 只列前三，第四名及其统计不上榜
        assertFalse(line.contains("四轮"));
        assertTrue(line.contains("失败1"));
        assertTrue(line.contains("受限0"));
        assertTrue(line.contains("1009×1"));
    }

    @Test
    public void emptyStatsProduceNoSummaryLine() {
        assertEquals("", ModuleStats.roundSummary());
    }

    @Test
    public void snapshotIsDeepCopy() {
        ModuleStats.record("庄园", TodayLedger.DONE, 100L);
        ModuleStats.snapshot().get(0).runs = 99;

        assertEquals(1, byName("庄园").runs);
    }

    private static ModuleStats.Stat byName(String name) {
        for (ModuleStats.Stat stat : ModuleStats.snapshot()) {
            if (stat.module.equals(name)) {
                return stat;
            }
        }
        throw new AssertionError("未找到模块统计：" + name);
    }
}
