package io.github.daqinshihuang.sesame.model.task.protectEcology;

import org.junit.Test;

import java.util.Calendar;

import static org.junit.Assert.*;

public class ProtectDailyQuotaTest {

    private static final class MemPersister implements ProtectDailyQuota.Persister {
        String data = "";

        @Override
        public String read() {
            return data;
        }

        @Override
        public void write(String json) {
            data = json;
        }
    }

    private static long at(int year, int month0, int day, int hour) {
        Calendar c = Calendar.getInstance(ProtectClock.BUSINESS_TZ);
        c.clear();
        c.set(year, month0, day, hour, 0, 0);
        return c.getTimeInMillis();
    }

    private static final long DAY1 = at(2026, 11, 23, 10);
    private static final long DAY2 = at(2026, 11, 24, 10);

    @Test
    public void recordPersistsAcrossRestart() {
        MemPersister p = new MemPersister();
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, p);
        assertEquals(1, q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));

        ProtectDailyQuota q2 = new ProtectDailyQuota("u1", DAY1 + 1000, p);
        assertEquals(1, q2.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1 + 1000));
        assertEquals("2026-12-23", q2.dayKey());
    }

    @Test
    public void newBusinessDayResetsCounts() {
        MemPersister p = new MemPersister();
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, p);
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);

        ProtectDailyQuota next = new ProtectDailyQuota("u1", DAY2, p);
        assertEquals(0, next.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY2));
        assertEquals("2026-12-24", next.dayKey());
    }

    @Test
    public void longLivedInstanceRollsOverAtMidnight() {
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, new MemPersister());
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        assertTrue(q.rollIfNeeded(DAY2));
        assertEquals(0, q.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY2));
        assertEquals("2026-12-24", q.dayKey());
        assertFalse(q.rollIfNeeded(DAY2));
    }

    @Test
    public void canDoAndRemainingHonorLimit() {
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, new MemPersister());
        assertTrue(q.canDo(ProtectDailyQuota.SCOPE_RESERVE, "1001", 2, DAY1));
        assertEquals(2, q.remaining(ProtectDailyQuota.SCOPE_RESERVE, "1001", 2, DAY1));
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        assertTrue(q.canDo(ProtectDailyQuota.SCOPE_RESERVE, "1001", 2, DAY1));
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        assertFalse(q.canDo(ProtectDailyQuota.SCOPE_RESERVE, "1001", 2, DAY1));
        assertEquals(0, q.remaining(ProtectDailyQuota.SCOPE_RESERVE, "1001", 2, DAY1));
    }

    @Test
    public void nonPositiveLimitIsNeverAllowed() {
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, new MemPersister());
        assertFalse(q.canDo(ProtectDailyQuota.SCOPE_RESERVE, "1001", 0, DAY1));
        assertFalse(q.canDo(ProtectDailyQuota.SCOPE_RESERVE, "1001", -3, DAY1));
        assertEquals(0, q.remaining(ProtectDailyQuota.SCOPE_RESERVE, "1001", 0, DAY1));
    }

    @Test
    public void scopesAreIsolated() {
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, new MemPersister());
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        assertEquals(0, q.count(ProtectDailyQuota.SCOPE_BEACH, "1001", DAY1));
        assertEquals(0, q.count(ProtectDailyQuota.SCOPE_RESERVE, "1002", DAY1));
        assertEquals(1, q.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
    }

    @Test
    public void uidMismatchDoesNotInheritCounts() {
        MemPersister p = new MemPersister();
        ProtectDailyQuota a = new ProtectDailyQuota("u1", DAY1, p);
        a.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);

        ProtectDailyQuota b = new ProtectDailyQuota("u2", DAY1, p);
        assertEquals(0, b.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
        // u2 写入后文件归 u2；u1 再读也不继承
        b.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        ProtectDailyQuota a2 = new ProtectDailyQuota("u1", DAY1, p);
        assertEquals(0, a2.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
    }

    @Test
    public void corruptFileIsTolerated() {
        MemPersister p = new MemPersister();
        p.data = "{not-json";
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, p);
        assertEquals(0, q.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        ProtectDailyQuota q2 = new ProtectDailyQuota("u1", DAY1, p);
        assertEquals(1, q2.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
    }

    @Test
    public void nonPositiveDeltaDoesNotChangeCount() {
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, new MemPersister());
        assertEquals(0, q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", -5, DAY1));
        assertEquals(0, q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", 0, DAY1));
        assertEquals(0, q.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
    }

    @Test
    public void nullScopeAndIdAreNormalized() {
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, new MemPersister());
        q.record(null, null, DAY1);
        assertEquals(1, q.count(null, null, DAY1));
        assertEquals(1, q.count("", "  ", DAY1));
    }

    @Test
    public void clearResetsPersistedCounts() {
        MemPersister p = new MemPersister();
        ProtectDailyQuota q = new ProtectDailyQuota("u1", DAY1, p);
        q.record(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1);
        q.clear(DAY1);
        assertEquals(0, q.count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
        assertEquals(0, new ProtectDailyQuota("u1", DAY1, p).count(ProtectDailyQuota.SCOPE_RESERVE, "1001", DAY1));
    }
}
