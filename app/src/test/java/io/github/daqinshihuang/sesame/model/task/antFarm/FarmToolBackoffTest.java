package io.github.daqinshihuang.sesame.model.task.antFarm;

import org.junit.Test;

import static org.junit.Assert.*;

public class FarmToolBackoffTest {

    @Test
    public void exponentialGrowth() {
        long b0 = FarmToolBackoff.delayMs(0, 1000, 2.0, 0, 100_000, 0);
        long b1 = FarmToolBackoff.delayMs(1, 1000, 2.0, 0, 100_000, 0);
        long b2 = FarmToolBackoff.delayMs(2, 1000, 2.0, 0, 100_000, 0);
        assertEquals(1000L, b0);
        assertEquals(2000L, b1);
        assertEquals(4000L, b2);
    }

    @Test
    public void cappedAtMax() {
        long d = FarmToolBackoff.delayMs(20, 1000, 2.0, 0, 60_000, 0);
        assertEquals(60_000L, d);
    }

    @Test
    public void jitterWithinBound() {
        long d = FarmToolBackoff.delayMs(0, 1000, 2.0, 500, 100_000, 137L);
        assertTrue(d >= 1000L);
        assertTrue(d <= 1500L);
    }

    @Test
    public void jitterNeverExceedsCap() {
        // base 已达 cap，再加抖动也不能超 cap
        long d = FarmToolBackoff.delayMs(10, 1000, 2.0, 2000, 60_000, 999L);
        assertEquals(60_000L, d);
    }

    @Test
    public void familyShareDelayReasonable() {
        long d0 = FarmToolBackoff.familyShareDelayMs(0, 10L);
        assertTrue(d0 >= 5_000L && d0 <= 7_000L);
        long dBig = FarmToolBackoff.familyShareDelayMs(10, 10L);
        assertEquals(60_000L, dBig);
    }

    @Test
    public void shouldRetryStopsAtMax() {
        assertTrue(FarmToolBackoff.shouldRetry(0, 3));
        assertTrue(FarmToolBackoff.shouldRetry(2, 3));
        assertFalse(FarmToolBackoff.shouldRetry(3, 3));
        assertFalse(FarmToolBackoff.shouldRetry(4, 3));
    }

    @Test
    public void negativeAttemptTreatedAsZero() {
        assertEquals(
                FarmToolBackoff.delayMs(0, 1000, 2.0, 0, 100_000, 0),
                FarmToolBackoff.delayMs(-5, 1000, 2.0, 0, 100_000, 0));
    }
}
