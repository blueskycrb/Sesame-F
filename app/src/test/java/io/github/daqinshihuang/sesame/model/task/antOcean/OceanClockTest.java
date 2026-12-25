package io.github.daqinshihuang.sesame.model.task.antOcean;

import org.junit.Test;

import java.util.Calendar;
import java.util.TimeZone;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OceanClockTest {

    private static final TimeZone BJ = TimeZone.getTimeZone("Asia/Shanghai");
    private static final TimeZone UTC = TimeZone.getTimeZone("UTC");

    private static long t(TimeZone tz, int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance(tz);
        c.clear();
        c.set(y, mo - 1, d, h, mi, 0);
        return c.getTimeInMillis();
    }

    private static long bj(int y, int mo, int d, int h, int mi) {
        return t(BJ, y, mo, d, h, mi);
    }

    @Test
    public void todayKeyUsesBeijingTimeRegardlessOfInstant() {
        // UTC 2026-12-22 16:30 == 北京 2026-12-23 00:30
        long instant = t(UTC, 2026, 12, 22, 16, 30);
        assertEquals("2026-12-23", OceanClock.todayKey(instant));
        assertEquals("2026-12-22", OceanClock.todayKey(instant, UTC));
        // 北京同一天差 1 分钟
        long before = t(UTC, 2026, 12, 22, 15, 59);
        assertEquals("2026-12-22", OceanClock.todayKey(before));
    }

    @Test
    public void hourOfDayFollowsZone() {
        long instant = t(UTC, 2026, 12, 23, 2, 15);
        assertEquals(10, OceanClock.hourOfDay(instant));
        assertEquals(2, OceanClock.hourOfDay(instant, UTC));
    }

    @Test
    public void dayScopedAppendsBusinessDay() {
        long now = bj(2026, 12, 23, 10, 0);
        assertEquals("Ocean::FISH_APPRAISE_LIMIT@2026-12-23",
                OceanClock.dayScoped("Ocean::FISH_APPRAISE_LIMIT", now));
        assertEquals("tag@2026-12-23", OceanClock.dayScoped("  tag  ", now));
        assertEquals("@2026-12-23", OceanClock.dayScoped(null, now));
    }

    @Test
    public void startOfDayAndCountdown() {
        long now = bj(2026, 12, 23, 10, 0);
        long start = OceanClock.startOfDay(now);
        assertEquals(bj(2026, 12, 23, 0, 0), start);
        long next = OceanClock.startOfNextDay(now);
        assertEquals(start + OceanClock.DAY_MS, next);
        assertEquals(14L * 60L * 60L * 1000L, OceanClock.millisUntilNextDay(now));
        // 自定义时区：UTC 当日 0 点
        long utcStart = OceanClock.startOfDay(t(UTC, 2026, 12, 23, 5, 0), UTC);
        assertEquals(t(UTC, 2026, 12, 23, 0, 0), utcStart);
    }

    @Test
    public void sameDayUsesBusinessZone() {
        long lateEvening = bj(2026, 12, 23, 23, 59);
        long nextMorning = bj(2026, 12, 24, 0, 1);
        assertTrue(OceanClock.isSameDay(lateEvening, bj(2026, 12, 23, 0, 0)));
        assertFalse(OceanClock.isSameDay(lateEvening, nextMorning));
        // UTC 仍属 12-23 的两个时刻，在北京已是 12-24，不再同日
        long u1 = t(UTC, 2026, 12, 23, 15, 59);
        long u2 = t(UTC, 2026, 12, 23, 16, 1);
        assertFalse(OceanClock.isSameDay(u1, u2));
        assertTrue(OceanClock.isSameDay(u1, u2, UTC));
    }

    @Test
    public void isExpiredComparesSavedDayKey() {
        long now = bj(2026, 12, 23, 10, 0);
        assertFalse(OceanClock.isExpired("2026-12-23", now));
        assertFalse(OceanClock.isExpired(" 2026-12-23 ", now));
        assertTrue(OceanClock.isExpired("2026-12-22", now));
        assertTrue(OceanClock.isExpired(null, now));
        assertTrue(OceanClock.isExpired("  ", now));
    }
}
