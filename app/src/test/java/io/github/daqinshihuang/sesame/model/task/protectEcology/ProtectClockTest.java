package io.github.daqinshihuang.sesame.model.task.protectEcology;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.*;

public class ProtectClockTest {

    private static long t(int year, int month0, int day, int hour, int minute) {
        Calendar c = Calendar.getInstance(ProtectClock.BUSINESS_TZ);
        c.clear();
        c.set(year, month0, day, hour, minute, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingEvenWhenUtcDiffers() {
        long now = t(2026, 11, 23, 0, 30); // 北京时间 2026-12-23 00:30，UTC 仍是 12-22 16:30
        assertEquals("2026-12-23", ProtectClock.todayKey(now));
        assertEquals("2026-12-22", ProtectClock.todayKey(now, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void startOfDayAndNextDayBoundaries() {
        long now = t(2026, 11, 23, 0, 30);
        assertEquals(t(2026, 11, 23, 0, 0), ProtectClock.startOfDay(now));
        assertEquals(t(2026, 11, 24, 0, 0), ProtectClock.startOfNextDay(now));
        assertEquals(84_600_000L, ProtectClock.millisUntilNextDay(now));
    }

    @Test
    public void millisUntilNextDayAtExactBoundaryIsFullDay() {
        long midnight = t(2026, 11, 23, 0, 0);
        assertEquals(24L * 60 * 60 * 1000, ProtectClock.millisUntilNextDay(midnight));
    }

    @Test
    public void isSameDayAcrossMidnight() {
        assertTrue(ProtectClock.isSameDay(t(2026, 11, 23, 0, 0), t(2026, 11, 23, 23, 59)));
        assertFalse(ProtectClock.isSameDay(t(2026, 11, 23, 23, 59), t(2026, 11, 24, 0, 1)));
    }

    @Test
    public void monthAndYearRollover() {
        long nye = t(2026, 11, 31, 23, 59);
        assertEquals("2026-12-31", ProtectClock.todayKey(nye));
        assertEquals(t(2027, 0, 1, 0, 0), ProtectClock.startOfNextDay(nye));
        assertEquals("2027-01-01", ProtectClock.todayKey(ProtectClock.startOfNextDay(nye)));
    }

    @Test
    public void hourOfDayInBusinessZone() {
        long now = t(2026, 11, 23, 6, 0);
        assertEquals(6, ProtectClock.hourOfDay(now));
        assertEquals(22, ProtectClock.hourOfDay(now, TimeZone.getTimeZone("UTC")));
    }
}
