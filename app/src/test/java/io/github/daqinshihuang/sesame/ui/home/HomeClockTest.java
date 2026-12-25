package io.github.daqinshihuang.sesame.ui.home;

import org.junit.Test;

import java.time.Instant;
import java.time.ZonedDateTime;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class HomeClockTest {

    private static long beijing(int y, int m, int d, int h, int min, int s) {
        return ZonedDateTime.of(y, m, d, h, min, s, 0, HomeClock.BUSINESS_TZ)
                .toInstant().toEpochMilli();
    }

    @Test
    public void todayKeyFormatsBeijingDate() {
        assertEquals("2026-12-23", HomeClock.todayKey(beijing(2026, 12, 23, 10, 26, 6)));
    }

    @Test
    public void todayKeyHonorsBeijingMidnight() {
        long before = beijing(2026, 12, 22, 23, 59, 59) + 999L;
        long after = beijing(2026, 12, 23, 0, 0, 0);
        assertEquals("2026-12-22", HomeClock.todayKey(before));
        assertEquals("2026-12-23", HomeClock.todayKey(after));
        assertEquals(1L, after - before);
    }

    @Test
    public void todayKeyIsNotUtcDay() {
        // UTC 16:00 = 北京次日 00:00：按 UTC 取日会差一天
        long t = Instant.parse("2026-12-22T16:00:00Z").toEpochMilli();
        assertEquals("2026-12-23", HomeClock.todayKey(t));
        assertEquals("2026-12-22", HomeClock.todayKey(t - 1L));
    }

    @Test
    public void startOfDayIsBeijingMidnight() {
        long noon = beijing(2026, 12, 23, 12, 0, 0);
        assertEquals(beijing(2026, 12, 23, 0, 0, 0), HomeClock.startOfDay(noon));
        assertEquals("2026-12-23", HomeClock.todayKey(HomeClock.startOfDay(noon)));
    }

    @Test
    public void startOfNextDayIsNextMidnight() {
        long t = beijing(2026, 12, 23, 12, 0, 0);
        assertEquals(beijing(2026, 12, 24, 0, 0, 0), HomeClock.startOfNextDay(t));
        assertEquals("2026-12-24", HomeClock.todayKey(HomeClock.startOfNextDay(t)));
        assertEquals(HomeClock.startOfNextDay(t), HomeClock.startOfDay(HomeClock.startOfNextDay(t)));
    }

    @Test
    public void startOfDayCrossesMonthAndYear() {
        long newYearEve = beijing(2026, 12, 31, 23, 59, 59);
        assertEquals(beijing(2027, 1, 1, 0, 0, 0), HomeClock.startOfNextDay(newYearEve));
        assertEquals("2027-01-01", HomeClock.todayKey(HomeClock.startOfNextDay(newYearEve)));
    }

    @Test
    public void millisUntilNextDayCountsDown() {
        long lastSecond = beijing(2026, 12, 23, 23, 59, 59);
        assertEquals(1000L, HomeClock.millisUntilNextDay(lastSecond));
        assertEquals(500L, HomeClock.millisUntilNextDay(lastSecond + 500L));
        assertEquals(1L, HomeClock.millisUntilNextDay(beijing(2026, 12, 24, 0, 0, 0) - 1L));
    }

    @Test
    public void millisUntilNextDayNeverZeroOrNegative() {
        long midnight = beijing(2026, 12, 23, 0, 0, 0);
        assertEquals(24L * 60L * 60L * 1000L, HomeClock.millisUntilNextDay(midnight));
        assertTrue(HomeClock.millisUntilNextDay(beijing(2026, 12, 23, 23, 59, 59) + 999L) >= 1L);
    }

    @Test
    public void isSameDayAroundMidnight() {
        long a = beijing(2026, 12, 23, 23, 59, 59);
        long b = beijing(2026, 12, 24, 0, 0, 0);
        assertFalse(HomeClock.isSameDay(a, b));
        assertTrue(HomeClock.isSameDay(a, beijing(2026, 12, 23, 0, 0, 0)));
    }

    @Test
    public void isStaleTreatsNullAndBlankAsStale() {
        long now = beijing(2026, 12, 23, 10, 0, 0);
        assertTrue(HomeClock.isStale(null, now));
        assertTrue(HomeClock.isStale("", now));
        assertTrue(HomeClock.isStale("   ", now));
    }

    @Test
    public void isStaleComparesDayKey() {
        long now = beijing(2026, 12, 23, 10, 0, 0);
        assertFalse(HomeClock.isStale("2026-12-23", now));
        assertTrue(HomeClock.isStale("2026-12-22", now));
    }

    @Test
    public void hourOfDayUsesBeijingTime() {
        assertEquals(0, HomeClock.hourOfDay(beijing(2026, 12, 23, 0, 0, 0)));
        assertEquals(23, HomeClock.hourOfDay(beijing(2026, 12, 23, 23, 59, 59)));
        // UTC 16:00 → 北京 00:00
        assertEquals(0, HomeClock.hourOfDay(Instant.parse("2026-12-22T16:00:00Z").toEpochMilli()));
    }

    @Test
    public void epochZeroIsBeijingMorning() {
        assertEquals("1970-01-01", HomeClock.todayKey(0L));
        assertEquals(8, HomeClock.hourOfDay(0L));
    }
}
