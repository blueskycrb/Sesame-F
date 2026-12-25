package io.github.daqinshihuang.sesame.model.task.antStall;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StallClockTest {

    private static long beijing(int y, int month, int day, int h, int min) {
        Calendar c = Calendar.getInstance(StallClock.BUSINESS_TZ);
        c.set(y, month - 1, day, h, min, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingCalendar() throws Exception {
        long ts = beijing(2026, 12, 23, 0, 30);
        assertEquals("2026-12-23", StallClock.todayKey(ts));
    }

    @Test
    public void todayKeyPadsMonthAndDay() throws Exception {
        long ts = beijing(2026, 1, 5, 12, 0);
        assertEquals("2026-01-05", StallClock.todayKey(ts));
    }

    @Test
    public void beijingDayBoundaryIsNotUtcDayBoundary() throws Exception {
        // UTC 2026-12-22 16:30 == 北京 2026-12-23 00:30
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.set(2026, Calendar.DECEMBER, 22, 16, 30, 0);
        utc.set(Calendar.MILLISECOND, 0);
        assertEquals("2026-12-23", StallClock.todayKey(utc.getTimeInMillis()));
    }

    @Test
    public void dayScopedAppendsBusinessDayAndTrimsTag() throws Exception {
        long ts = beijing(2026, 12, 23, 8, 0);
        assertEquals("stall::donate@2026-12-23", StallClock.dayScoped(" stall::donate ", ts));
        assertEquals("@2026-12-23", StallClock.dayScoped(null, ts));
    }

    @Test
    public void nextDayResetsScopedFlag() throws Exception {
        long day1 = beijing(2026, 12, 23, 23, 59);
        long day2 = beijing(2026, 12, 24, 0, 1);
        String k1 = StallClock.dayScoped("stall::donate", day1);
        String k2 = StallClock.dayScoped("stall::donate", day2);
        assertFalse(k1.equals(k2));
        assertTrue(k1.endsWith("@2026-12-23"));
        assertTrue(k2.endsWith("@2026-12-24"));
    }

    @Test
    public void startOfDayAndNextDay() throws Exception {
        long ts = beijing(2026, 12, 23, 15, 45);
        long start = StallClock.startOfDay(ts);
        assertEquals(beijing(2026, 12, 23, 0, 0), start);
        assertEquals(beijing(2026, 12, 24, 0, 0), StallClock.startOfNextDay(ts));
        assertEquals(24L * 60L * 60L * 1000L, StallClock.startOfNextDay(ts) - start);
    }

    @Test
    public void millisUntilNextDay() throws Exception {
        long ts = beijing(2026, 12, 23, 0, 30);
        assertEquals(23L * 60L * 60L * 1000L + 30L * 60L * 1000L,
                StallClock.millisUntilNextDay(ts));
        assertEquals(60_000L, StallClock.millisUntilNextDay(beijing(2026, 12, 23, 23, 59)));
        assertEquals(StallClock.DAY_MS, StallClock.millisUntilNextDay(beijing(2026, 12, 24, 0, 0)));
    }

    @Test
    public void isSameDayAcrossBeijingMidnight() throws Exception {
        long before = beijing(2026, 12, 23, 23, 59);
        long after = beijing(2026, 12, 24, 0, 1);
        assertTrue(StallClock.isSameDay(before, beijing(2026, 12, 23, 0, 1)));
        assertFalse(StallClock.isSameDay(before, after));
    }

    @Test
    public void isExpired() throws Exception {
        long ts = beijing(2026, 12, 23, 10, 0);
        assertTrue(StallClock.isExpired(null, ts));
        assertTrue(StallClock.isExpired(" ", ts));
        assertTrue(StallClock.isExpired("2026-12-22", ts));
        assertFalse(StallClock.isExpired("2026-12-23", ts));
        assertFalse(StallClock.isExpired(" 2026-12-23 ", ts));
    }

    @Test
    public void hourOfDay() throws Exception {
        long ts = beijing(2026, 12, 23, 21, 0);
        assertEquals(21, StallClock.hourOfDay(ts));
    }
}
