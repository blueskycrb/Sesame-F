package io.github.daqinshihuang.sesame.model.task.antMember;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MemberClockTest {

    private static long beijing(int y, int month, int day, int h, int min) {
        Calendar c = Calendar.getInstance(MemberClock.BUSINESS_TZ);
        c.set(y, month - 1, day, h, min, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingCalendar() {
        assertEquals("2026-12-23", MemberClock.todayKey(beijing(2026, 12, 23, 0, 30)));
    }

    @Test
    public void todayKeyPadsMonthAndDay() {
        assertEquals("2026-01-05", MemberClock.todayKey(beijing(2026, 1, 5, 12, 0)));
    }

    @Test
    public void beijingDayBoundaryIsNotUtcDayBoundary() {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.set(2026, Calendar.DECEMBER, 22, 16, 30, 0);
        utc.set(Calendar.MILLISECOND, 0);
        assertEquals("2026-12-23", MemberClock.todayKey(utc.getTimeInMillis()));
    }

    @Test
    public void dayScopedAppendsBusinessDayAndTrimsTag() {
        long ts = beijing(2026, 12, 23, 8, 0);
        assertEquals("member::sign@2026-12-23",
                MemberClock.dayScoped(" member::sign ", ts));
        assertEquals("@2026-12-23", MemberClock.dayScoped(null, ts));
    }

    @Test
    public void nextDayResetsScopedFlag() {
        long day1 = beijing(2026, 12, 23, 23, 59);
        long day2 = beijing(2026, 12, 24, 0, 1);
        assertFalse(MemberClock.dayScoped("member::sign", day1)
                .equals(MemberClock.dayScoped("member::sign", day2)));
        assertTrue(MemberClock.dayScoped("member::sign", day1).endsWith("@2026-12-23"));
        assertTrue(MemberClock.dayScoped("member::sign", day2).endsWith("@2026-12-24"));
    }

    @Test
    public void startOfDayAndNextDay() {
        long ts = beijing(2026, 12, 23, 15, 45);
        long start = MemberClock.startOfDay(ts);
        assertEquals(beijing(2026, 12, 23, 0, 0), start);
        assertEquals(beijing(2026, 12, 24, 0, 0), MemberClock.startOfNextDay(ts));
        assertEquals(MemberClock.DAY_MS, MemberClock.startOfNextDay(ts) - start);
    }

    @Test
    public void millisUntilNextDay() {
        long ts = beijing(2026, 12, 23, 0, 30);
        assertEquals(23L * 60L * 60L * 1000L + 30L * 60L * 1000L,
                MemberClock.millisUntilNextDay(ts));
        assertEquals(60_000L, MemberClock.millisUntilNextDay(beijing(2026, 12, 23, 23, 59)));
        assertEquals(MemberClock.DAY_MS,
                MemberClock.millisUntilNextDay(beijing(2026, 12, 24, 0, 0)));
    }

    @Test
    public void isSameDayAcrossBeijingMidnight() {
        long before = beijing(2026, 12, 23, 23, 59);
        long after = beijing(2026, 12, 24, 0, 0);
        assertFalse(MemberClock.isSameDay(before, after));
        assertTrue(MemberClock.isSameDay(before, beijing(2026, 12, 23, 0, 0)));
    }

    @Test
    public void isExpiredRejectsNullAndOtherDay() {
        long ts = beijing(2026, 12, 23, 10, 0);
        assertTrue(MemberClock.isExpired(null, ts));
        assertTrue(MemberClock.isExpired("  ", ts));
        assertTrue(MemberClock.isExpired("2026-12-22", ts));
        assertFalse(MemberClock.isExpired("2026-12-23", ts));
        assertFalse(MemberClock.isExpired(" 2026-12-23 ", ts));
    }

    @Test
    public void hourOfDayFollowsBusinessZone() {
        long ts = beijing(2026, 12, 23, 21, 30);
        assertEquals(21, MemberClock.hourOfDay(ts));
        assertEquals(13, MemberClock.hourOfDay(ts, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void dayStartHandlesDstFreeZone() {
        long ts = beijing(2026, 6, 1, 23, 59);
        assertEquals(beijing(2026, 6, 2, 0, 0), MemberClock.startOfNextDay(ts));
        assertEquals(MemberClock.DAY_MS,
                MemberClock.startOfNextDay(ts) - MemberClock.startOfDay(ts));
    }
}
