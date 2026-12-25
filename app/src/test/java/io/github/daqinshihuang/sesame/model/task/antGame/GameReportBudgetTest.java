package io.github.daqinshihuang.sesame.model.task.antGame;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GameReportBudgetTest {

    private static final class MemStore implements GameReportBudget.Store {
        String content = "";
        int writes;

        @Override
        public String read() {
            return content;
        }

        @Override
        public void write(String value) {
            content = value;
            writes++;
        }
    }

    private static long at(int year, int month, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        c.set(Calendar.YEAR, year);
        c.set(Calendar.MONTH, month - 1);
        c.set(Calendar.DAY_OF_MONTH, day);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void tryConsumeCountsPerGameAndTotal() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(store, "u1", 3, 10, 0L, now);
        assertTrue(budget.tryConsume("appA", now));
        assertTrue(budget.tryConsume("appA", now));
        assertEquals(2, budget.usedToday("appA", now));
        assertEquals(1, budget.remainingToday("appA", now));
        assertTrue(budget.tryConsume("appA", now));
        assertFalse(budget.tryConsume("appA", now));
        assertEquals(3, budget.usedToday("appA", now));
        assertEquals(0, budget.remainingToday("appA", now));
        assertEquals(3, budget.totalToday(now));
        // 另一个 appId 仍有自己的额度
        assertTrue(budget.tryConsume("appB", now));
        assertEquals(1, budget.usedToday("appB", now));
    }

    @Test
    public void globalDailyCapStopsAllGames() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(store, "u1", 5, 3, 0L, now);
        assertTrue(budget.tryConsume("a", now));
        assertTrue(budget.tryConsume("b", now));
        assertTrue(budget.tryConsume("c", now));
        assertFalse(budget.tryConsume("d", now));
        assertEquals(0, budget.usedToday("d", now));
        assertEquals(3, budget.totalToday(now));
    }

    @Test
    public void perGameZeroMeansUnlimited() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(store, "u1", 0, 0, 0L, now);
        for (int i = 0; i < 100; i++) {
            assertTrue(budget.tryConsume("a", now));
        }
        assertEquals(Integer.MAX_VALUE, budget.remainingToday("a", now));
        assertEquals(100, budget.usedToday("a", now));
    }

    @Test
    public void nullOrBlankAppIdIsRejected() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(store, "u1", 3, 10, 0L, now);
        assertFalse(budget.canConsume(null, now));
        assertFalse(budget.canConsume("  ", now));
        assertFalse(budget.tryConsume(null, now));
        assertEquals(0, budget.totalToday(now));
    }

    @Test
    public void minIntervalDelayBefore() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(store, "u1", 5, 20, 1200L, now);
        assertEquals(0L, budget.delayBefore("a", now));
        budget.markRequest("a", now);
        assertEquals(1200L, budget.delayBefore("a", now));
        assertEquals(400L, budget.delayBefore("a", now + 800L));
        assertEquals(0L, budget.delayBefore("a", now + 1200L));
        assertEquals(0L, budget.delayBefore("a", now + 5000L));
        // 时钟回拨时按满间隔等待，避免跳过节流
        assertEquals(1200L, budget.delayBefore("a", now - 50L));
    }

    @Test
    public void dayRolloverResetsMemoryCounts() {
        MemStore store = new MemStore();
        long day1 = at(2026, 12, 23, 23, 59);
        long day2 = at(2026, 12, 24, 0, 1);
        GameReportBudget budget = new GameReportBudget(store, "u1", 2, 10, 0L, day1);
        assertTrue(budget.tryConsume("a", day1));
        assertTrue(budget.tryConsume("a", day1));
        assertFalse(budget.tryConsume("a", day1));
        // 跨北京零点：重新计数
        assertTrue(budget.tryConsume("a", day2));
        assertEquals(1, budget.usedToday("a", day2));
        assertEquals(1, budget.totalToday(day2));
    }

    @Test
    public void statePersistsAcrossInstancesSameDay() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget first = new GameReportBudget(store, "u1", 3, 10, 0L, now);
        assertTrue(first.tryConsume("a", now));
        assertTrue(first.tryConsume("a", now));
        first.markRequest("a", now);
        assertTrue(store.writes >= 3);

        GameReportBudget second = new GameReportBudget(store, "u1", 3, 10, 1000L, now + 300L);
        assertEquals(2, second.usedToday("a", now + 300L));
        assertEquals(1, second.remainingToday("a", now + 300L));
        assertEquals(700L, second.delayBefore("a", now + 300L));
        assertTrue(second.tryConsume("a", now + 300L));
        assertFalse(second.tryConsume("a", now + 300L));
    }

    @Test
    public void staleDayOrOtherScopeFromStoreIsIgnored() throws Exception {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget writer = new GameReportBudget(store, "u1", 3, 10, 0L, now);
        writer.tryConsume("a", now);
        writer.tryConsume("a", now);

        // 换账号：scope 不同，忽略上一账号的落盘
        GameReportBudget otherUid = new GameReportBudget(store, "u2", 3, 10, 0L, now);
        assertEquals(0, otherUid.usedToday("a", now));

        // 次日重新加载：day 不一致，忽略
        long nextDay = at(2026, 12, 24, 9, 0);
        GameReportBudget next = new GameReportBudget(store, "u1", 3, 10, 0L, nextDay);
        assertEquals(0, next.usedToday("a", nextDay));
        assertTrue(next.tryConsume("a", nextDay));
    }

    @Test
    public void corruptedStoreFallsBackToEmpty() {
        MemStore store = new MemStore();
        store.content = "{not-json";
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(store, "u1", 2, 10, 0L, now);
        assertEquals(0, budget.usedToday("a", now));
        assertTrue(budget.tryConsume("a", now));
        assertEquals(1, budget.usedToday("a", now));
    }

    @Test
    public void storeWriteFailureDoesNotBreakMemoryCount() {
        GameReportBudget.Store failing = new GameReportBudget.Store() {
            @Override
            public String read() {
                return "";
            }

            @Override
            public void write(String content) {
                throw new IllegalStateException("disk full");
            }
        };
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(failing, "u1", 2, 10, 0L, now);
        assertTrue(budget.tryConsume("a", now));
        assertTrue(budget.tryConsume("a", now));
        assertFalse(budget.tryConsume("a", now));
        assertEquals(2, budget.usedToday("a", now));
    }

    @Test
    public void nullStoreStillWorksInMemory() {
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(null, "u1", 1, 10, 0L, now);
        assertTrue(budget.tryConsume("a", now));
        assertFalse(budget.tryConsume("a", now));
    }

    @Test
    public void debugSummaryContainsDayAndCounts() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget budget = new GameReportBudget(store, "u1", 5, 10, 0L, now);
        budget.tryConsume("a", now);
        budget.tryConsume("a", now);
        String s = budget.debugSummary(now);
        assertTrue(s.contains("day=2026-12-23"));
        assertTrue(s.contains("total=2/10"));
        assertTrue(s.contains("a=2"));
    }

    @Test
    public void blankScopeStillMatchesEmptyStoredScope() {
        MemStore store = new MemStore();
        long now = at(2026, 12, 23, 10, 0);
        GameReportBudget writer = new GameReportBudget(store, null, 3, 10, 0L, now);
        writer.tryConsume("a", now);
        GameReportBudget reader = new GameReportBudget(store, "", 3, 10, 0L, now);
        assertEquals(1, reader.usedToday("a", now));
    }
}
