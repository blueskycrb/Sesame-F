package io.github.daqinshihuang.sesame.model.task.antDodo;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DodoClockTest {

    private static long t(int y, int mo, int d, int h, int mi, int s) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        c.clear();
        c.set(y, mo - 1, d, h, mi, s);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingBusinessDay() {
        // 北京时间 2026-12-23 00:30 == UTC 2026-12-22 16:30
        long now = t(2026, 12, 23, 0, 30, 0);
        assertEquals("2026-12-23", DodoClock.todayKey(now));
        assertEquals("2026-12-22", DodoClock.todayKey(now, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void startOfDayAndNextDayAreInBusinessZone() {
        long now = t(2026, 12, 23, 15, 30, 0);
        assertEquals(t(2026, 12, 23, 0, 0, 0), DodoClock.startOfDay(now));
        assertEquals(t(2026, 12, 24, 0, 0, 0), DodoClock.startOfNextDay(now));
        assertEquals(8L * 60 * 60 * 1000 + 30L * 60 * 1000, DodoClock.millisUntilNextDay(now));
    }

    @Test
    public void sameDayAcrossMidnightBoundary() {
        long a = t(2026, 12, 23, 23, 59, 59);
        long b = t(2026, 12, 24, 0, 0, 0);
        assertFalse(DodoClock.isSameDay(a, b));
        assertTrue(DodoClock.isSameDay(a, a - 1000));
    }

    @Test
    public void parseEndDateAcceptsDateOnlyFormats() {
        long expected = t(2026, 12, 31, 23, 59, 59);
        assertEquals(expected, DodoClock.parseEndDate("2026-12-31"));
        assertEquals(expected, DodoClock.parseEndDate("2026.12.31"));
        assertEquals(expected, DodoClock.parseEndDate("2026/12/31"));
        assertEquals(expected, DodoClock.parseEndDate(" 2026-12-31 "));
    }

    @Test
    public void parseEndDateAcceptsDateTimeFormats() {
        assertEquals(t(2026, 12, 31, 20, 0, 0), DodoClock.parseEndDate("2026-12-31 20:00:00"));
        assertEquals(t(2026, 12, 31, 20, 0, 0), DodoClock.parseEndDate("2026.12.31 20:00:00"));
        assertEquals(t(2026, 12, 31, 20, 0, 0), DodoClock.parseEndDate("2026/12/31 20:00:00"));
        assertEquals(t(2026, 12, 31, 20, 0, 0), DodoClock.parseEndDate("2026-12-31T20:00:00"));
        assertEquals(t(2026, 12, 31, 20, 5, 0), DodoClock.parseEndDate("2026-12-31 20:05"));
    }

    @Test
    public void parseEndDateNeverFallsBackToNow() {
        assertEquals(0L, DodoClock.parseEndDate(null));
        assertEquals(0L, DodoClock.parseEndDate(""));
        assertEquals(0L, DodoClock.parseEndDate("   "));
        assertEquals(0L, DodoClock.parseEndDate("2026-13-40"));
        assertEquals(0L, DodoClock.parseEndDate("2026-12-31 23:59:59abc"));
        assertEquals(0L, DodoClock.parseEndDate("2026-12-31 extra"));
        assertEquals(0L, DodoClock.parseEndDate("not-a-date"));
    }

    @Test
    public void parseEndDateHonorsGivenZone() {
        assertEquals(t(2026, 12, 31, 23, 59, 59),
                DodoClock.parseEndDate("2026-12-31", TimeZone.getTimeZone("Asia/Shanghai")));
        long utc = DodoClock.parseEndDate("2026-12-31", TimeZone.getTimeZone("UTC"));
        assertEquals(t(2027, 1, 1, 7, 59, 59), utc);
    }

    @Test
    public void isLastDayBoundary() {
        // end = 2026-12-31 23:59:59；最后一天起点 = end - 24h = 2026-12-30 23:59:59
        String end = "2026-12-31";
        assertFalse(DodoClock.isLastDay(end, t(2026, 12, 30, 23, 59, 58)));
        assertTrue(DodoClock.isLastDay(end, t(2026, 12, 30, 23, 59, 59)));
        assertTrue(DodoClock.isLastDay(end, t(2026, 12, 31, 12, 0, 0)));
        assertTrue(DodoClock.isLastDay(end, t(2027, 1, 1, 0, 0, 0)));
    }

    @Test
    public void isLastDayFalseWhenEndDateUnparseable() {
        long now = t(2026, 12, 23, 10, 0, 0);
        assertFalse(DodoClock.isLastDay(null, now));
        assertFalse(DodoClock.isLastDay("", now));
        assertFalse(DodoClock.isLastDay("garbage", now));
    }

    @Test
    public void isLastDayWithExplicitZone() {
        String end = "2026-12-31";
        long now = t(2026, 12, 31, 12, 0, 0); // 北京 12-31 12:00 == UTC 12-31 04:00
        assertTrue(DodoClock.isLastDay(end, now, TimeZone.getTimeZone("Asia/Shanghai")));
        // 按 UTC 结束是 2027-01-01 07:59:59，最后一天起点为 2026-12-31 07:59:59，此刻也在窗口内
        assertTrue(DodoClock.isLastDay(end, now, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void hourOfDayInBusinessZone() {
        long now = t(2026, 12, 23, 6, 0, 0);
        assertEquals(6, DodoClock.hourOfDay(now));
        assertEquals(22, DodoClock.hourOfDay(now, TimeZone.getTimeZone("UTC")));
    }
}
