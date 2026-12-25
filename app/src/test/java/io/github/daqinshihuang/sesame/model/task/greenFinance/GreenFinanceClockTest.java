package io.github.daqinshihuang.sesame.model.task.greenFinance;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GreenFinanceClockTest {

    private static long beijing(int y, int month, int day, int h, int min) {
        Calendar c = Calendar.getInstance(GreenFinanceClock.BUSINESS_TZ);
        c.set(y, month - 1, day, h, min, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    private static long utc(int y, int month, int day, int h, int min) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        c.set(y, month - 1, day, h, min, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingCalendar() {
        assertEquals("2026-12-23", GreenFinanceClock.todayKey(beijing(2026, 12, 23, 0, 30)));
    }

    @Test
    public void todayKeyPadsMonthAndDay() {
        assertEquals("2026-01-05", GreenFinanceClock.todayKey(beijing(2026, 1, 5, 12, 0)));
    }

    @Test
    public void beijingDayBoundaryIsNotUtcDayBoundary() {
        assertEquals("2026-12-23", GreenFinanceClock.todayKey(utc(2026, 12, 22, 16, 30)));
    }

    @Test
    public void dayScopedAppendsBusinessDayAndTrimsTag() {
        long ts = beijing(2026, 12, 23, 8, 0);
        assertEquals("greenFinance::signIn@2026-12-23",
                GreenFinanceClock.dayScoped(" greenFinance::signIn ", ts));
        assertEquals("@2026-12-23", GreenFinanceClock.dayScoped(null, ts));
    }

    @Test
    public void nextDayResetsScopedFlag() {
        long day1 = beijing(2026, 12, 23, 23, 59);
        long day2 = beijing(2026, 12, 24, 0, 1);
        assertFalse(GreenFinanceClock.dayScoped("greenFinance::tick::lsxd", day1)
                .equals(GreenFinanceClock.dayScoped("greenFinance::tick::lsxd", day2)));
        assertTrue(GreenFinanceClock.dayScoped("greenFinance::tick::lsxd", day1).endsWith("@2026-12-23"));
        assertTrue(GreenFinanceClock.dayScoped("greenFinance::tick::lsxd", day2).endsWith("@2026-12-24"));
    }

    @Test
    public void weekKeyUsesIsoWeekYear() {
        assertEquals("2026-W52", GreenFinanceClock.weekKey(beijing(2026, 12, 23, 10, 0)));
        assertEquals("2026-W53", GreenFinanceClock.weekKey(beijing(2026, 12, 28, 0, 10)));
        // 2027-01-01 周五仍属于 2026 年第 53 周（ISO 周年份带年份，跨年不撞号）
        assertEquals("2026-W53", GreenFinanceClock.weekKey(beijing(2027, 1, 1, 9, 0)));
        assertEquals("2027-W01", GreenFinanceClock.weekKey(beijing(2027, 1, 4, 0, 10)));
    }

    @Test
    public void weekKeyFollowsBusinessZoneAtUtcBoundary() {
        long instant = utc(2026, 12, 27, 16, 30);
        assertEquals("2026-W53", GreenFinanceClock.weekKey(instant, GreenFinanceClock.BUSINESS_TZ));
        assertEquals("2026-W52", GreenFinanceClock.weekKey(instant, TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void weekScopedAppendsIsoWeek() {
        long ts = beijing(2026, 12, 23, 8, 0);
        assertEquals("greenFinance::prizes@2026-W52",
                GreenFinanceClock.weekScoped("greenFinance::prizes", ts));
        assertEquals("@2026-W52", GreenFinanceClock.weekScoped("  ", ts));
    }

    @Test
    public void isSameWeekAcrossYearBoundary() {
        long dec31 = beijing(2026, 12, 31, 23, 0);
        long jan1 = beijing(2027, 1, 1, 0, 30);
        long jan4 = beijing(2027, 1, 4, 0, 10);
        assertTrue(GreenFinanceClock.isSameWeek(dec31, jan1));
        assertFalse(GreenFinanceClock.isSameWeek(jan1, jan4));
    }

    @Test
    public void startOfDayAndNextDay() {
        long ts = beijing(2026, 12, 23, 15, 45);
        long start = GreenFinanceClock.startOfDay(ts);
        assertEquals(beijing(2026, 12, 23, 0, 0), start);
        assertEquals(beijing(2026, 12, 24, 0, 0), GreenFinanceClock.startOfNextDay(ts));
        assertEquals(GreenFinanceClock.DAY_MS, GreenFinanceClock.startOfNextDay(ts) - start);
    }

    @Test
    public void millisUntilNextDay() {
        long ts = beijing(2026, 12, 23, 0, 30);
        assertEquals(23L * 60L * 60L * 1000L + 30L * 60L * 1000L,
                GreenFinanceClock.millisUntilNextDay(ts));
        assertEquals(60_000L,
                GreenFinanceClock.millisUntilNextDay(beijing(2026, 12, 23, 23, 59)));
        assertEquals(GreenFinanceClock.DAY_MS,
                GreenFinanceClock.millisUntilNextDay(beijing(2026, 12, 24, 0, 0)));
    }

    @Test
    public void isSameDayAcrossBeijingMidnight() {
        long before = beijing(2026, 12, 23, 23, 59);
        long after = beijing(2026, 12, 24, 0, 0);
        assertFalse(GreenFinanceClock.isSameDay(before, after));
        assertTrue(GreenFinanceClock.isSameDay(before, beijing(2026, 12, 23, 0, 0)));
    }

    @Test
    public void isExpiredRejectsNullAndOtherDay() {
        long ts = beijing(2026, 12, 23, 10, 0);
        assertTrue(GreenFinanceClock.isExpired(null, ts));
        assertTrue(GreenFinanceClock.isExpired("  ", ts));
        assertTrue(GreenFinanceClock.isExpired("2026-12-22", ts));
        assertFalse(GreenFinanceClock.isExpired("2026-12-23", ts));
        assertFalse(GreenFinanceClock.isExpired(" 2026-12-23 ", ts));
    }

    @Test
    public void isWeekExpiredRejectsNullAndOtherWeek() {
        long ts = beijing(2026, 12, 23, 10, 0);
        assertTrue(GreenFinanceClock.isWeekExpired(null, ts));
        assertTrue(GreenFinanceClock.isWeekExpired("  ", ts));
        assertTrue(GreenFinanceClock.isWeekExpired("2026-W51", ts));
        assertFalse(GreenFinanceClock.isWeekExpired("2026-W52", ts));
        assertFalse(GreenFinanceClock.isWeekExpired(" 2026-W52 ", ts));
    }

    @Test
    public void endOfDayUsesBeijingCalendar() {
        long ts = beijing(2026, 12, 23, 15, 45);
        assertEquals(beijing(2026, 12, 24, 0, 0) - 1, GreenFinanceClock.endOfDay(ts));
        // UTC 仍是 12 月 22 日，但北京已到 12 月 23 日，应取北京当天末尾
        assertEquals(beijing(2026, 12, 24, 0, 0) - 1,
                GreenFinanceClock.endOfDay(utc(2026, 12, 22, 16, 30)));
    }

    @Test
    public void hourOfDayFollowsBusinessZone() {
        long ts = beijing(2026, 12, 23, 21, 30);
        assertEquals(21, GreenFinanceClock.hourOfDay(ts));
        assertEquals(13, GreenFinanceClock.hourOfDay(ts, TimeZone.getTimeZone("UTC")));
    }
}
