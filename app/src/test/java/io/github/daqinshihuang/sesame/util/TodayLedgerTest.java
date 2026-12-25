package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

/**
 * 今日台账的展示语义：跑过的模块不能因为下一轮被跳过就倒回「未执行」。
 * <p>这正是用户最容易误解的一条——页面上「未执行」必须意味着今天真的没跑过。
 */
public class TodayLedgerTest {

    @Test
    public void completedModuleIsNotOverwrittenByLaterSkip() {
        TodayLedger.start("森林");
        TodayLedger.finish("森林", TodayLedger.DONE, 1234L, "");
        TodayLedger.skip("森林", "未到执行条件");

        TodayLedger.Entry entry = find("森林");
        assertEquals(TodayLedger.DONE, entry.state);
        assertEquals(1234L, entry.costMs);
        assertEquals("", entry.reason);
    }

    @Test
    public void skipKeepsReasonWhenNeverRan() {
        TodayLedger.skip("庄园", "风控限停中");

        TodayLedger.Entry entry = find("庄园");
        assertEquals(TodayLedger.SKIPPED, entry.state);
        assertEquals("风控限停中", entry.reason);
    }

    @Test
    public void cancelledRunCarriesReason() {
        TodayLedger.start("农场");
        TodayLedger.finish("农场", TodayLedger.CANCELLED, 800L, "服务端限流，已暂停至 10:00");

        TodayLedger.Entry entry = find("农场");
        assertEquals(TodayLedger.CANCELLED, entry.state);
        assertTrue(entry.reason.contains("限流"));
    }

    @Test
    public void snapshotIsSortedByLatestActivity() throws Exception {
        TodayLedger.start("物种");
        TodayLedger.finish("物种", TodayLedger.DONE, 10L, "");
        Thread.sleep(5L);
        TodayLedger.start("海洋");
        TodayLedger.finish("海洋", TodayLedger.DONE, 10L, "");

        List<TodayLedger.Entry> entries = TodayLedger.snapshot();
        assertEquals("海洋", entries.get(0).module);
    }

    @Test
    public void onlyActualResultsAccumulate() {
        TodayLedger.Entry running = TodayLedger.start("测试实际累计");
        try (TodayLedger.Scope ignored = TodayLedger.bind(running)) {
            TodayLedger.actual("收取能量", 5, "g", "好友A实收5g");
            TodayLedger.actual("收取能量", 7, "g", "好友B实收7g");
            TodayLedger.estimate("页面预计可收100g");
            TodayLedger.pending("商品待支付10积分");
            TodayLedger.failure("收蛋失败：库存不足");
        }
        TodayLedger.finish(running, TodayLedger.DONE, 10L, "", 2, false);

        TodayLedger.Entry entry = find("测试实际累计");
        assertEquals(1, entry.totals.size());
        assertEquals(12L, entry.totals.get("收取能量").value);
        assertEquals(5, entry.details.size());
        assertEquals(TodayLedger.ESTIMATE, entry.details.get(2).kind);
        assertEquals(TodayLedger.PENDING, entry.details.get(3).kind);
        assertEquals(TodayLedger.FAILED, entry.details.get(4).kind);
    }

    @Test
    public void sameAccountRoundsKeepActualTotals() {
        TodayLedger.Entry first = TodayLedger.start("测试跨轮累计");
        try (TodayLedger.Scope ignored = TodayLedger.bind(first)) {
            TodayLedger.actual("施肥消耗", 600, "g", "主树实耗600g");
        }
        TodayLedger.finish(first, TodayLedger.DONE, 10L, "", 1, false);

        TodayLedger.Entry second = TodayLedger.start("测试跨轮累计");
        try (TodayLedger.Scope ignored = TodayLedger.bind(second)) {
            TodayLedger.actual("施肥消耗", 300, "g", "主树实耗300g");
        }
        TodayLedger.finish(second, TodayLedger.DONE, 20L, "", 1, false);

        TodayLedger.Entry entry = find("测试跨轮累计");
        assertEquals(900L, entry.totals.get("施肥消耗").value);
        assertEquals(2, entry.details.size());
        assertEquals(20L, entry.costMs);
    }

    @Test
    public void snapshotWithSameLabelKeepsLatestValue() {
        TodayLedger.Entry running = TodayLedger.start("测试状态快照");
        try (TodayLedger.Scope ignored = TodayLedger.bind(running)) {
            TodayLedger.snapshot("饲料库存", "180g");
            TodayLedger.snapshot("饲料库存", "360g");
        }
        TodayLedger.finish(running, TodayLedger.DONE, 10L, "");

        TodayLedger.Entry entry = find("测试状态快照");
        assertEquals(1, entry.snapshots.size());
        assertEquals("360g", entry.snapshots.get("饲料库存"));
    }

    @Test
    public void detailLimitDoesNotTruncateActualTotals() {
        TodayLedger.Entry running = TodayLedger.start("测试明细上限");
        try (TodayLedger.Scope ignored = TodayLedger.bind(running)) {
            for (int i = 0; i < 35; i++) {
                TodayLedger.actual("浇水次数", 1, "次", "第" + (i + 1) + "次");
            }
        }
        TodayLedger.finish(running, TodayLedger.DONE, 10L, "");

        TodayLedger.Entry entry = find("测试明细上限");
        assertEquals(30, entry.details.size());
        assertEquals("第6次", entry.details.get(0).text);
        assertEquals(35L, entry.totals.get("浇水次数").value);
    }

    private static TodayLedger.Entry find(String module) {
        for (TodayLedger.Entry entry : TodayLedger.snapshot()) {
            if (module.equals(entry.module)) {
                return entry;
            }
        }
        throw new AssertionError("台账里没有模块: " + module);
    }
}
