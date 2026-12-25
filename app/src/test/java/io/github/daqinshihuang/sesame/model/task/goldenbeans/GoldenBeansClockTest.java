package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GoldenBeansClockTest {

    private static long beijing(int y, int month, int day, int h, int min) {
        Calendar c = Calendar.getInstance(GoldenBeansClock.BUSINESS_TZ);
        c.set(y, month - 1, day, h, min, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingCalendar() {
        long ts = beijing(2026, 12, 23, 0, 30);
        assertEquals("2026-12-23", GoldenBeansClock.todayKey(ts));
    }

    @Test
    public void todayKeyPadsMonthAndDay() {
        long ts = beijing(2026, 1, 5, 12, 0);
        assertEquals("2026-01-05", GoldenBeansClock.todayKey(ts));
    }

    @Test
    public void beijingDayBoundaryIsNotUtcDayBoundary() {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.set(2026, Calendar.DECEMBER, 22, 16, 30, 0);
        utc.set(Calendar.MILLISECOND, 0);
        assertEquals("2026-12-23", GoldenBeansClock.todayKey(utc.getTimeInMillis()));
    }

    @Test
    public void dayScopedAppendsBusinessDayAndTrimsTag() {
        long ts = beijing(2026, 12, 23, 8, 0);
        assertEquals("goldenBeans::sign::MASTER@2026-12-23",
                GoldenBeansClock.dayScoped(" goldenBeans::sign::MASTER ", ts));
        assertEquals("@2026-12-23", GoldenBeansClock.dayScoped(null, ts));
    }

    @Test
    public void nextDayResetsScopedFlag() {
        long day1 = beijing(2026, 12, 23, 23, 59);
        long day2 = beijing(2026, 12, 24, 0, 1);
        String k1 = GoldenBeansClock.dayScoped("goldenBeans::mallCatalogue", day1);
        String k2 = GoldenBeansClock.dayScoped("goldenBeans::mallCatalogue", day2);
        assertFalse(k1.equals(k2));
        assertTrue(k1.endsWith("@2026-12-23"));
        assertTrue(k2.endsWith("@2026-12-24"));
    }

    @Test
    public void startOfDayAndNextDay() {
        long ts = beijing(2026, 12, 23, 15, 45);
        long start = GoldenBeansClock.startOfDay(ts);
        assertEquals(beijing(2026, 12, 23, 0, 0), start);
        assertEquals(beijing(2026, 12, 24, 0, 0), GoldenBeansClock.startOfNextDay(ts));
        assertEquals(GoldenBeansClock.DAY_MS, GoldenBeansClock.startOfNextDay(ts) - start);
    }

    @Test
    public void millisUntilNextDay() {
        long ts = beijing(2026, 12, 23, 0, 30);
        assertEquals(23L * 60L * 60L * 1000L + 30L * 60L * 1000L,
                GoldenBeansClock.millisUntilNextDay(ts));
        assertEquals(60_000L, GoldenBeansClock.millisUntilNextDay(beijing(2026, 12, 23, 23, 59)));
        assertEquals(GoldenBeansClock.DAY_MS,
                GoldenBeansClock.millisUntilNextDay(beijing(2026, 12, 24, 0, 0)));
    }

    @Test
    public void isSameDayAcrossBeijingMidnight() {
        long before = beijing(2026, 12, 23, 23, 59);
        long after = beijing(2026, 12, 24, 0, 0);
        assertFalse(GoldenBeansClock.isSameDay(before, after));
        assertTrue(GoldenBeansClock.isSameDay(before, beijing(2026, 12, 23, 0, 0)));
    }

    @Test
    public void isExpiredRejectsNullAndOtherDay() {
        long ts = beijing(2026, 12, 23, 10, 0);
        assertTrue(GoldenBeansClock.isExpired(null, ts));
        assertTrue(GoldenBeansClock.isExpired("  ", ts));
        assertTrue(GoldenBeansClock.isExpired("2026-12-22", ts));
        assertFalse(GoldenBeansClock.isExpired("2026-12-23", ts));
    }

    @Test
    public void hourOfDayUsesBeijingTimezone() {
        long ts = beijing(2026, 12, 23, 21, 15);
        assertEquals(21, GoldenBeansClock.hourOfDay(ts));
        assertEquals(13, GoldenBeansClock.hourOfDay(ts, TimeZone.getTimeZone("UTC")));
    }
}
