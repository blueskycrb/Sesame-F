package io.github.daqinshihuang.sesame.model.task.antDodo;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DodoGiftBudgetTest {

    private static final class MemStore implements DodoGiftBudget.Store {
        String data = "";
        int writes;

        @Override
        public String read() {
            return data;
        }

        @Override
        public void write(String content) {
            data = content;
            writes++;
        }
    }

    private static long t(int y, int mo, int d, int h) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        c.clear();
        c.set(y, mo - 1, d, h, 0, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void allowsUntilDailyLimit() {
        long now = t(2026, 12, 23, 10);
        DodoGiftBudget b = new DodoGiftBudget(new MemStore(), "u1", 2, 5, now);
        assertTrue(b.canGift("a", now));
        assertTrue(b.markGift("a", now));
        assertTrue(b.markGift("b", now));
        assertEquals(2, b.totalToday(now));
        assertFalse(b.canGift("c", now));
        assertFalse(b.markGift("c", now));
        assertEquals(2, b.totalToday(now));
        assertEquals(0, b.remainingToday(now));
    }

    @Test
    public void perTargetLimitEnforced() {
        long now = t(2026, 12, 23, 10);
        DodoGiftBudget b = new DodoGiftBudget(new MemStore(), "u1", 10, 1, now);
        assertTrue(b.markGift("a", now));
        assertFalse(b.canGift("a", now));
        assertFalse(b.markGift("a", now));
        assertEquals(1, b.targetCountToday("a", now));
        assertTrue(b.canGift("b", now));
        assertTrue(b.markGift("b", now));
        assertEquals(2, b.totalToday(now));
    }

    @Test
    public void rejectsWithoutPersistingWhenOverBudget() {
        long now = t(2026, 12, 23, 10);
        MemStore store = new MemStore();
        DodoGiftBudget b = new DodoGiftBudget(store, "u1", 1, 1, now);
        assertTrue(b.markGift("a", now));
        assertEquals(1, store.writes);
        assertFalse(b.markGift("a", now));
        assertFalse(b.markGift("b", now));
        assertEquals(1, store.writes);
    }

    @Test
    public void persistsAcrossRestart() {
        long now = t(2026, 12, 23, 10);
        MemStore store = new MemStore();
        DodoGiftBudget first = new DodoGiftBudget(store, "u1", 5, 3, now);
        first.markGift("a", now);
        first.markGift("a", now);
        first.markGift("b", now);
        assertEquals(3, first.totalToday(now));

        DodoGiftBudget restarted = new DodoGiftBudget(store, "u1", 5, 3, now);
        assertEquals(3, restarted.totalToday(now));
        assertEquals(2, restarted.targetCountToday("a", now));
        assertEquals(1, restarted.targetCountToday("b", now));
        assertTrue(restarted.canGift("c", now));
    }

    @Test
    public void resetsOnNextBusinessDay() {
        long day1 = t(2026, 12, 23, 23);
        long day2 = t(2026, 12, 24, 1);
        MemStore store = new MemStore();
        DodoGiftBudget b = new DodoGiftBudget(store, "u1", 1, 1, day1);
        assertTrue(b.markGift("a", day1));
        assertEquals(1, b.totalToday(day1));
        assertFalse(b.canGift("a", day1));

        assertEquals(0, b.totalToday(day2));
        assertTrue(b.canGift("a", day2));
        assertTrue(b.markGift("a", day2));
        assertEquals(1, b.totalToday(day2));
    }

    @Test
    public void ignoresStoreFromOtherUid() {
        long now = t(2026, 12, 23, 10);
        MemStore store = new MemStore();
        DodoGiftBudget u1 = new DodoGiftBudget(store, "u1", 5, 5, now);
        u1.markGift("a", now);
        u1.markGift("a", now);

        DodoGiftBudget u2 = new DodoGiftBudget(store, "u2", 5, 5, now);
        assertEquals(0, u2.totalToday(now));
        assertEquals(0, u2.targetCountToday("a", now));
        assertTrue(u2.markGift("a", now));
        // 落盘后为 u2 自己的记录
        assertEquals(1, new DodoGiftBudget(store, "u2", 5, 5, now).totalToday(now));
        assertEquals("u2", readJson(store).optString("uid"));
    }

    @Test
    public void ignoresStoreFromOtherDay() {
        long day1 = t(2026, 12, 23, 10);
        long day2 = t(2026, 12, 24, 10);
        MemStore store = new MemStore();
        DodoGiftBudget b = new DodoGiftBudget(store, "u1", 5, 5, day1);
        b.markGift("a", day1);
        assertEquals(1, new DodoGiftBudget(store, "u1", 5, 5, day1).totalToday(day1));
        assertEquals(0, new DodoGiftBudget(store, "u1", 5, 5, day2).totalToday(day2));
    }

    @Test
    public void toleratesCorruptStoreAndRewrites() {
        long now = t(2026, 12, 23, 10);
        MemStore store = new MemStore();
        store.data = "not-a-json{{{";
        DodoGiftBudget b = new DodoGiftBudget(store, "u1", 5, 3, now);
        assertEquals(0, b.totalToday(now));
        assertTrue(b.markGift("a", now));
        assertEquals(1, readJson(store).optInt("total"));
    }

    @Test
    public void nullTargetIsNeverAllowed() {
        long now = t(2026, 12, 23, 10);
        DodoGiftBudget b = new DodoGiftBudget(new MemStore(), "u1", 5, 3, now);
        assertFalse(b.canGift(null, now));
        assertFalse(b.markGift(null, now));
        assertFalse(b.canGift("   ", now));
        assertFalse(b.markGift("", now));
        assertEquals(0, b.totalToday(now));
    }

    @Test
    public void worksInMemoryWithoutStore() {
        long now = t(2026, 12, 23, 10);
        DodoGiftBudget b = new DodoGiftBudget(null, "u1", 2, 2, now);
        assertTrue(b.markGift("a", now));
        assertTrue(b.markGift("a", now));
        assertFalse(b.canGift("a", now));
        assertEquals(2, b.totalToday(now));
    }

    @Test
    public void zeroLimitBlocksEverything() {
        long now = t(2026, 12, 23, 10);
        DodoGiftBudget zeroDaily = new DodoGiftBudget(new MemStore(), "u1", 0, 5, now);
        assertFalse(zeroDaily.canGift("a", now));
        DodoGiftBudget zeroTarget = new DodoGiftBudget(new MemStore(), "u1", 5, 0, now);
        assertFalse(zeroTarget.canGift("a", now));
    }

    private static JSONObject readJson(MemStore store) {
        try {
            return new JSONObject(store.data);
        } catch (Throwable t) {
            return new JSONObject();
        }
    }
}
