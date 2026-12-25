package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AnswerAIBudgetTest {

    private static long beijing(int y, int month, int day, int h, int min) {
        Calendar c = Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
        c.set(y, month - 1, day, h, min, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static final class MemStore implements AnswerAIBudget.Store {
        String data;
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

    private static Map<String, Integer> limits(String cat, int limit) {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put(cat, limit);
        return m;
    }

    private static Map<String, Long> intervals(String cat, long ms) {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put(cat, ms);
        return m;
    }

    @Test
    public void defaultLimitsAndIntervals() {
        Map<String, Integer> l = AnswerAIBudget.defaultLimits();
        assertEquals(Integer.valueOf(200), l.get(AnswerAIBudget.CAT_AI_CUSTOM));
        assertEquals(Integer.valueOf(100), l.get(AnswerAIBudget.CAT_AI_TONGYI));
        assertEquals(Integer.valueOf(100), l.get(AnswerAIBudget.CAT_AI_GEMINI));
        assertEquals(Integer.valueOf(80), l.get(AnswerAIBudget.CAT_BAIDU));
        assertEquals(Integer.valueOf(30), l.get(AnswerAIBudget.CAT_COMMAND));
        Map<String, Long> i = AnswerAIBudget.defaultIntervals();
        assertEquals(Long.valueOf(1_500L), i.get(AnswerAIBudget.CAT_AI_CUSTOM));
        assertEquals(Long.valueOf(1_500L), i.get(AnswerAIBudget.CAT_BAIDU));
        assertEquals(Long.valueOf(0L), i.get(AnswerAIBudget.CAT_COMMAND));
    }

    @Test
    public void tryConsumeStopsAtLimitAndPersists() {
        long ts = beijing(2026, 12, 23, 10, 0);
        MemStore store = new MemStore();
        AnswerAIBudget b = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_AI_CUSTOM, 2), null, ts);
        assertTrue(b.tryConsume(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertTrue(b.tryConsume(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertFalse(b.tryConsume(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertEquals(2, store.writes);
        assertEquals(2, b.count(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertEquals(0, b.remaining(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertEquals(2, b.limit(AnswerAIBudget.CAT_AI_CUSTOM));
        assertEquals("global", b.scope());
    }

    @Test
    public void canConsumeDoesNotWriteOrCount() {
        long ts = beijing(2026, 12, 23, 10, 0);
        MemStore store = new MemStore();
        AnswerAIBudget b = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_AI_CUSTOM, 1), null, ts);
        assertTrue(b.canConsume(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertEquals(0, store.writes);
        assertEquals(0, b.count(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertFalse(b.canConsume("unknown", ts));
    }

    @Test
    public void zeroLimitAndUnknownCategoryRejected() {
        long ts = beijing(2026, 12, 23, 10, 0);
        AnswerAIBudget b = new AnswerAIBudget(new MemStore(), "u1",
                limits(AnswerAIBudget.CAT_BAIDU, 0), null, ts);
        assertFalse(b.tryConsume(AnswerAIBudget.CAT_BAIDU, ts));
        assertFalse(b.tryConsume("missing", ts));
        assertEquals(0, b.limit("missing"));
    }

    @Test
    public void nullLimitsMeansEmptyBudget() {
        long ts = beijing(2026, 12, 23, 10, 0);
        AnswerAIBudget b = new AnswerAIBudget(new MemStore(), "u1", null, null, ts);
        assertFalse(b.canConsume(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        assertEquals(0L, b.interval(AnswerAIBudget.CAT_AI_CUSTOM));
    }

    @Test
    public void crossDayClearsCounts() {
        long day1 = beijing(2026, 12, 23, 23, 50);
        long day2 = beijing(2026, 12, 24, 0, 10);
        AnswerAIBudget b = new AnswerAIBudget(new MemStore(), "global",
                limits(AnswerAIBudget.CAT_BAIDU, 5), null, day1);
        assertTrue(b.tryConsume(AnswerAIBudget.CAT_BAIDU, day1));
        assertEquals("2026-12-23", b.dayKey());
        assertEquals(1, b.count(AnswerAIBudget.CAT_BAIDU, day1));
        assertEquals(0, b.count(AnswerAIBudget.CAT_BAIDU, day2));
        assertEquals("2026-12-24", b.dayKey());
        assertTrue(b.tryConsume(AnswerAIBudget.CAT_BAIDU, day2));
        assertEquals(1, b.count(AnswerAIBudget.CAT_BAIDU, day2));
    }

    @Test
    public void scopeIsolationIgnoresOtherScopeData() {
        long ts = beijing(2026, 12, 23, 10, 0);
        MemStore store = new MemStore();
        AnswerAIBudget global = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_COMMAND, 5), null, ts);
        assertTrue(global.tryConsume(AnswerAIBudget.CAT_COMMAND, ts));
        assertTrue(global.tryConsume(AnswerAIBudget.CAT_COMMAND, ts));

        AnswerAIBudget other = new AnswerAIBudget(store, "u2",
                limits(AnswerAIBudget.CAT_COMMAND, 5), null, ts);
        assertEquals(0, other.count(AnswerAIBudget.CAT_COMMAND, ts));
        assertTrue(other.tryConsume(AnswerAIBudget.CAT_COMMAND, ts));
        assertEquals(1, other.count(AnswerAIBudget.CAT_COMMAND, ts));
        assertEquals(2, global.count(AnswerAIBudget.CAT_COMMAND, ts));
    }

    @Test
    public void persistedDataReloadsInNewInstance() {
        long ts = beijing(2026, 12, 23, 10, 0);
        MemStore store = new MemStore();
        AnswerAIBudget first = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_AI_GEMINI, 10), null, ts);
        assertTrue(first.tryConsume(AnswerAIBudget.CAT_AI_GEMINI, ts));
        assertTrue(first.tryConsume(AnswerAIBudget.CAT_AI_GEMINI, ts));

        AnswerAIBudget second = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_AI_GEMINI, 10), null, ts);
        assertEquals(2, second.count(AnswerAIBudget.CAT_AI_GEMINI, ts));
        assertEquals(8, second.remaining(AnswerAIBudget.CAT_AI_GEMINI, ts));
    }

    @Test
    public void persistedJsonContainsDayScopeAndCounts() throws Exception {
        long ts = beijing(2026, 12, 23, 10, 0);
        MemStore store = new MemStore();
        AnswerAIBudget b = new AnswerAIBudget(store, "u9",
                limits(AnswerAIBudget.CAT_BAIDU, 10), null, ts);
        assertTrue(b.tryConsume(AnswerAIBudget.CAT_BAIDU, ts));
        JSONObject json = new JSONObject(store.data);
        assertEquals("2026-12-23", json.getString("day"));
        assertEquals("u9", json.getString("scope"));
        assertEquals(1, json.getJSONObject("counts").getInt(AnswerAIBudget.CAT_BAIDU));
    }

    @Test
    public void corruptJsonTreatedAsEmptyBudget() {
        long ts = beijing(2026, 12, 23, 10, 0);
        MemStore store = new MemStore();
        store.data = "{not-json";
        AnswerAIBudget b = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_BAIDU, 2), null, ts);
        assertEquals(0, b.count(AnswerAIBudget.CAT_BAIDU, ts));
        assertTrue(b.tryConsume(AnswerAIBudget.CAT_BAIDU, ts));
        assertEquals(1, b.count(AnswerAIBudget.CAT_BAIDU, ts));
    }

    @Test
    public void persistedOtherDayIgnored() {
        long day1 = beijing(2026, 12, 23, 10, 0);
        long day2 = beijing(2026, 12, 24, 10, 0);
        MemStore store = new MemStore();
        AnswerAIBudget b1 = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_BAIDU, 5), null, day1);
        assertTrue(b1.tryConsume(AnswerAIBudget.CAT_BAIDU, day1));
        AnswerAIBudget b2 = new AnswerAIBudget(store, "global",
                limits(AnswerAIBudget.CAT_BAIDU, 5), null, day2);
        assertEquals(0, b2.count(AnswerAIBudget.CAT_BAIDU, day2));
    }

    @Test
    public void delayBeforeAndMarkRequest() {
        long ts = beijing(2026, 12, 23, 10, 0);
        AnswerAIBudget b = new AnswerAIBudget(new MemStore(), "global",
                limits(AnswerAIBudget.CAT_AI_CUSTOM, 10),
                intervals(AnswerAIBudget.CAT_AI_CUSTOM, 1_500L), ts);
        assertEquals(1_500L, b.interval(AnswerAIBudget.CAT_AI_CUSTOM));
        assertEquals(0L, b.delayBefore(AnswerAIBudget.CAT_AI_CUSTOM, ts));
        b.markRequest(AnswerAIBudget.CAT_AI_CUSTOM, ts);
        assertEquals(1_000L, b.delayBefore(AnswerAIBudget.CAT_AI_CUSTOM, ts + 500L));
        assertEquals(0L, b.delayBefore(AnswerAIBudget.CAT_AI_CUSTOM, ts + 1_500L));
        assertEquals(0L, b.delayBefore(AnswerAIBudget.CAT_BAIDU, ts));
    }

    @Test
    public void zeroIntervalMeansNoWait() {
        long ts = beijing(2026, 12, 23, 10, 0);
        AnswerAIBudget b = new AnswerAIBudget(new MemStore(), "global",
                limits(AnswerAIBudget.CAT_COMMAND, 10),
                intervals(AnswerAIBudget.CAT_COMMAND, 0L), ts);
        b.markRequest(AnswerAIBudget.CAT_COMMAND, ts);
        assertEquals(0L, b.delayBefore(AnswerAIBudget.CAT_COMMAND, ts + 1L));
    }

    @Test
    public void rollClearsLastRequestTimes() {
        long day1 = beijing(2026, 12, 23, 23, 59);
        long day2 = beijing(2026, 12, 24, 0, 1);
        AnswerAIBudget b = new AnswerAIBudget(new MemStore(), "global",
                limits(AnswerAIBudget.CAT_BAIDU, 10),
                intervals(AnswerAIBudget.CAT_BAIDU, 60_000L), day1);
        b.markRequest(AnswerAIBudget.CAT_BAIDU, day1);
        assertEquals(60_000L, b.delayBefore(AnswerAIBudget.CAT_BAIDU, day1));
        b.roll(day2);
        assertEquals(0L, b.delayBefore(AnswerAIBudget.CAT_BAIDU, day2));
    }
}
