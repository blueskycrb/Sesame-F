package io.github.daqinshihuang.sesame.model.task.antSports;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SportsClockTest {

    private static long beijing(int y, int month, int day, int h, int min) {
        Calendar c = Calendar.getInstance(SportsClock.BUSINESS_TZ);
        c.set(y, month - 1, day, h, min, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingCalendar() {
        assertEquals("2026-12-23", SportsClock.todayKey(beijing(2026, 12, 23, 0, 30)));
    }

    @Test
    public void todayKeyPadsMonthAndDay() {
        assertEquals("2026-01-05", SportsClock.todayKey(beijing(2026, 1, 5, 12, 0)));
    }

    @Test
    public void beijingDayBoundaryIsNotUtcDayBoundary() {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.set(2026, Calendar.DECEMBER, 22, 16, 30, 0);
        utc.set(Calendar.MILLISECOND, 0);
        assertEquals("2026-12-23", SportsClock.todayKey(utc.getTimeInMillis()));
    }

    @Test
    public void dayScopedAppendsBusinessDayAndTrimsTag() {
        long ts = beijing(2026, 12, 23, 8, 0);
        assertEquals("sport::syncStepPush@2026-12-23",
                SportsClock.dayScoped(" sport::syncStepPush ", ts));
        assertEquals("@2026-12-23", SportsClock.dayScoped(null, ts));
    }

    @Test
    public void nextDayResetsScopedFlag() {
        long day1 = beijing(2026, 12, 23, 23, 59);
        long day2 = beijing(2026, 12, 24, 0, 1);
        assertFalse(SportsClock.dayScoped("sports::risk1009", day1)
                .equals(SportsClock.dayScoped("sports::risk1009", day2)));
        assertTrue(SportsClock.dayScoped("sports::risk1009", day1).endsWith("@2026-12-23"));
        assertTrue(SportsClock.dayScoped("sports::risk1009", day2).endsWith("@2026-12-24"));
    }

    @Test
    public void startOfDayAndNextDay() {
        long ts = beijing(2026, 12, 23, 15, 45);
        long start = SportsClock.startOfDay(ts);
        assertEquals(beijing(2026, 12, 23, 0, 0), start);
        assertEquals(beijing(2026, 12, 24, 0, 0), SportsClock.startOfNextDay(ts));
        assertEquals(SportsClock.DAY_MS, SportsClock.startOfNextDay(ts) - start);
    }

    @Test
    public void millisUntilNextDay() {
        long ts = beijing(2026, 12, 23, 0, 30);
        assertEquals(23L * 60L * 60L * 1000L + 30L * 60L * 1000L,
                SportsClock.millisUntilNextDay(ts));
        assertEquals(60_000L, SportsClock.millisUntilNextDay(beijing(2026, 12, 23, 23, 59)));
        assertEquals(SportsClock.DAY_MS,
                SportsClock.millisUntilNextDay(beijing(2026, 12, 24, 0, 0)));
    }

    @Test
    public void isSameDayAcrossBeijingMidnight() {
        long before = beijing(2026, 12, 23, 23, 59);
        long after = beijing(2026, 12, 24, 0, 0);
        assertFalse(SportsClock.isSameDay(before, after));
        assertTrue(SportsClock.isSameDay(before, beijing(2026, 12, 23, 0, 0)));
    }

    @Test
    public void isExpiredRejectsNullAndOtherDay() {
        long ts = beijing(2026, 12, 23, 10, 0);
        assertTrue(SportsClock.isExpired(null, ts));
        assertTrue(SportsClock.isExpired("  ", ts));
        assertTrue(SportsClock.isExpired("2026-12-22", ts));
        assertFalse(SportsClock.isExpired("2026-12-23", ts));
        assertFalse(SportsClock.isExpired(" 2026-12-23 ", ts));
    }

    @Test
    public void hourOfDayFollowsBusinessZone() {
        long ts = beijing(2026, 12, 23, 21, 30);
        assertEquals(21, SportsClock.hourOfDay(ts));
        assertEquals(13, SportsClock.hourOfDay(ts, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void dayStartHandlesDstFreeZone() {
        long ts = beijing(2026, 6, 1, 23, 59);
        assertEquals(beijing(2026, 6, 2, 0, 0), SportsClock.startOfNextDay(ts));
        assertEquals(SportsClock.DAY_MS, SportsClock.startOfNextDay(ts) - SportsClock.startOfDay(ts));
    }
}
