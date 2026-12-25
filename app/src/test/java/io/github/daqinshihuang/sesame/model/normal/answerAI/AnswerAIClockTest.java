package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.junit.Test;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.Calendar;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AnswerAIClockTest {

    private static long beijing(int y, int month, int day, int h, int min, int sec) throws Exception {
        Calendar c = Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
        c.set(y, month - 1, day, h, min, sec);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    @Test
    public void todayKeyUsesBeijingDay() throws Exception {
        long ts = beijing(2026, 12, 23, 0, 0, 0);
        assertEquals("2026-12-23", AnswerAIClock.todayKey(ts));
        assertEquals("2026-12-22", AnswerAIClock.todayKey(ts - 1));
    }

    @Test
    public void utcEveningIsNextBeijingDay() throws Exception {
        long utcEvening = ZonedDateTime.of(2026, 12, 22, 16, 0, 0, 0, ZoneOffset.UTC)
                .toInstant().toEpochMilli();
        assertEquals("2026-12-23", AnswerAIClock.todayKey(utcEvening));
    }

    @Test
    public void dayScopedAppendsBeijingDay() throws Exception {
        long ts = beijing(2026, 2, 28, 12, 0, 0);
        assertEquals("answer@2026-02-28", AnswerAIClock.dayScoped("answer", ts));
        assertEquals("@2026-02-28", AnswerAIClock.dayScoped(null, ts));
        assertEquals("answer@2026-02-28", AnswerAIClock.dayScoped("  answer  ", ts));
    }

    @Test
    public void startOfDayIsBeijingMidnight() throws Exception {
        long ts = beijing(2026, 12, 23, 15, 30, 45);
        long start = AnswerAIClock.startOfDay(ts);
        assertEquals(beijing(2026, 12, 23, 0, 0, 0), start);
        assertTrue(start <= ts);
        assertEquals(beijing(2026, 12, 24, 0, 0, 0) - 1, start + 86_400_000L - 1);
    }

    @Test
    public void millisUntilNextDayAtLastSecond() throws Exception {
        long ts = beijing(2026, 12, 23, 23, 59, 59);
        assertEquals(1000L, AnswerAIClock.millisUntilNextDay(ts));
        assertEquals(86_400_000L, AnswerAIClock.millisUntilNextDay(
                beijing(2026, 12, 23, 0, 0, 0)));
        assertTrue(AnswerAIClock.millisUntilNextDay(ts) > 0L);
    }

    @Test
    public void isSameDayAcrossMidnight() throws Exception {
        long before = beijing(2026, 12, 23, 23, 59, 59);
        long after = beijing(2026, 12, 24, 0, 0, 1);
        assertFalse(AnswerAIClock.isSameDay(before, after));
        assertTrue(AnswerAIClock.isSameDay(before, before - 3_600_000L));
        assertTrue(AnswerAIClock.isSameDay(after, after + 1L));
    }

    @Test
    public void expiresAtAndIsExpiredBoundary() throws Exception {
        long now = 1_000_000L;
        assertEquals(now, AnswerAIClock.expiresAt(now, 0L));
        assertEquals(now, AnswerAIClock.expiresAt(now, -50L));
        long deadline = AnswerAIClock.expiresAt(now, 5_000L);
        assertFalse(AnswerAIClock.isExpired(deadline, deadline - 1));
        assertTrue(AnswerAIClock.isExpired(deadline, deadline));
        assertTrue(AnswerAIClock.isExpired(deadline, deadline + 1));
    }
}
