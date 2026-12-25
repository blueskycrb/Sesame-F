package io.github.daqinshihuang.sesame.model.task.antGame;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GameClockTest {

    private static long milli(int year, int month, int day, int hour, int minute, int second) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        c.set(Calendar.YEAR, year);
        c.set(Calendar.MONTH, month - 1);
        c.set(Calendar.DAY_OF_MONTH, day);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, second);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingDayBoundary() {
        // 北京 2026-12-23 00:00:01 = UTC 2026-12-22 16:00:01
        assertEquals("2026-12-23", GameClock.todayKey(milli(2026, 12, 23, 0, 0, 1)));
        // 北京 2026-12-22 23:59:59 = UTC 2026-12-22 15:59:59
        assertEquals("2026-12-22", GameClock.todayKey(milli(2026, 12, 22, 23, 59, 59)));
        // 用 UTC 时区看同一时刻，日期应差一天
        long t = milli(2026, 12, 23, 0, 0, 1);
        assertEquals("2026-12-22", GameClock.todayKey(t, TimeZone.getTimeZone("UTC")));
        assertEquals("2026-12-23", GameClock.todayKey(t));
    }

    @Test
    public void dayScopedAppendsBusinessDay() {
        long t = milli(2026, 12, 23, 10, 0, 0);
        assertEquals("game::flag@2026-12-23", GameClock.dayScoped("game::flag", t));
        assertEquals("game::flag@2026-12-23", GameClock.dayScoped("  game::flag  ", t));
        assertEquals("@2026-12-23", GameClock.dayScoped(null, t));
    }

    @Test
    public void startOfDayAndNextDayAreConsistent() {
        long t = milli(2026, 12, 23, 15, 30, 45);
        long start = GameClock.startOfDay(t);
        assertEquals(milli(2026, 12, 23, 0, 0, 0), start);
        assertEquals(GameClock.DAY_MS, GameClock.startOfNextDay(t) - start);
        assertEquals(start + GameClock.DAY_MS, GameClock.startOfDay(GameClock.startOfNextDay(t)));
    }

    @Test
    public void millisUntilNextDayIsNonNegativeAndExact() {
        long start = milli(2026, 12, 23, 0, 0, 0);
        assertEquals(GameClock.DAY_MS, GameClock.millisUntilNextDay(start));
        assertEquals(1L, GameClock.millisUntilNextDay(start + GameClock.DAY_MS - 1));
        // 正好在日界上时，距「下一个」日界仍是一整天；不少返回负数
        assertEquals(GameClock.DAY_MS, GameClock.millisUntilNextDay(start + GameClock.DAY_MS));
        assertEquals(GameClock.DAY_MS, GameClock.millisUntilNextDay(start + 2 * GameClock.DAY_MS));
    }

    @Test
    public void isSameDayRespectsBeijingBoundary() {
        long before = milli(2026, 12, 22, 23, 59, 59);
        long after = milli(2026, 12, 23, 0, 0, 1);
        assertFalse(GameClock.isSameDay(before, after));
        assertTrue(GameClock.isSameDay(before, milli(2026, 12, 22, 0, 0, 0)));
        // 北京 2026-12-23 00:00:01 在 UTC 是 12-22 16:00:01，与北京 12-22 23:59:59（UTC 15:59:59）同一天
        long utcBoundaryBefore = milli(2026, 12, 22, 23, 59, 59);
        long utcBoundaryAfter = milli(2026, 12, 23, 0, 0, 1);
        assertTrue(GameClock.isSameDay(utcBoundaryBefore, utcBoundaryAfter,
                TimeZone.getTimeZone("UTC")));
    }

    @Test
    public void isExpiredComparesTrimmedDayKey() {
        long now = milli(2026, 12, 23, 8, 0, 0);
        assertTrue(GameClock.isExpired(null, now));
        assertTrue(GameClock.isExpired("", now));
        assertTrue(GameClock.isExpired("2026-12-22", now));
        assertFalse(GameClock.isExpired("2026-12-23", now));
        assertFalse(GameClock.isExpired(" 2026-12-23 ", now));
    }

    @Test
    public void hourOfDayUsesGivenZone() {
        long t = milli(2026, 12, 23, 9, 30, 0);
        assertEquals(9, GameClock.hourOfDay(t));
        assertEquals(1, GameClock.hourOfDay(t, TimeZone.getTimeZone("UTC")));
        assertEquals(9, GameClock.hourOfDay(t, null)); // null 回退北京时区
    }

    @Test
    public void dayScopedChangesAcrossMidnight() {
        long before = milli(2026, 12, 22, 23, 59, 59);
        long after = milli(2026, 12, 23, 0, 0, 0);
        assertFalse(GameClock.dayScoped("t", before).equals(GameClock.dayScoped("t", after)));
        assertEquals("t@2026-12-23", GameClock.dayScoped("t", after));
    }
}
