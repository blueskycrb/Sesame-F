package io.github.daqinshihuang.sesame.model.task.antGame;

import org.junit.Test;

import java.util.Random;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GameReportPacerTest {

    private static final GameReportResultPolicy.Outcome OK = GameReportResultPolicy.Outcome.SUCCESS;
    private static final GameReportResultPolicy.Outcome FAIL = GameReportResultPolicy.Outcome.SERVER_BUSY;

    @Test
    public void freshAppIdIsAllowed() {
        GameReportPacer pacer = new GameReportPacer(3, 60_000L);
        assertTrue(pacer.allows("a", 1000L));
        assertFalse(pacer.isOpen("a", 1000L));
        assertEquals(0, pacer.consecutiveFailures("a"));
    }

    @Test
    public void failuresBelowThresholdStayAllowed() {
        GameReportPacer pacer = new GameReportPacer(3, 60_000L);
        pacer.record("a", FAIL, 1000L);
        pacer.record("a", FAIL, 2000L);
        assertEquals(2, pacer.consecutiveFailures("a"));
        assertTrue(pacer.allows("a", 3000L));
        assertFalse(pacer.isOpen("a", 3000L));
    }

    @Test
    public void thresholdOpensCircuitForCooldown() {
        GameReportPacer pacer = new GameReportPacer(3, 60_000L);
        pacer.record("a", FAIL, 1000L);
        pacer.record("a", FAIL, 2000L);
        pacer.record("a", FAIL, 3000L);
        assertTrue(pacer.isOpen("a", 3000L));
        assertFalse(pacer.allows("a", 3000L));
        assertFalse(pacer.allows("a", 62_999L));
        assertTrue(pacer.isOpen("a", 62_999L));
        assertFalse(pacer.isOpen("a", 63_000L));
    }

    @Test
    public void halfOpenAllowsOnlyOneProbe() {
        GameReportPacer pacer = new GameReportPacer(1, 10_000L);
        pacer.record("a", FAIL, 1000L);
        assertFalse(pacer.allows("a", 5000L));
        // 冷却结束：第一次放行（半开试探）
        assertTrue(pacer.allows("a", 11_000L));
        // 探测结果未回来前，不再放第二个
        assertFalse(pacer.allows("a", 11_001L));
        // 探测成功：恢复
        pacer.record("a", OK, 11_100L);
        assertTrue(pacer.allows("a", 11_200L));
        assertEquals(0, pacer.consecutiveFailures("a"));
    }

    @Test
    public void halfOpenFailureReopensImmediately() {
        GameReportPacer pacer = new GameReportPacer(3, 10_000L);
        pacer.record("a", FAIL, 1000L);
        pacer.record("a", FAIL, 2000L);
        pacer.record("a", FAIL, 3000L);
        long cooldownEnd = 3000L + 10_000L;
        assertTrue(pacer.allows("a", cooldownEnd));
        pacer.record("a", FAIL, cooldownEnd + 100L);
        assertTrue(pacer.isOpen("a", cooldownEnd + 200L));
        assertFalse(pacer.allows("a", cooldownEnd + 200L));
        assertTrue(pacer.allows("a", cooldownEnd + 10_100L));
    }

    @Test
    public void successResetsConsecutiveFailures() {
        GameReportPacer pacer = new GameReportPacer(3, 60_000L);
        pacer.record("a", FAIL, 1000L);
        pacer.record("a", FAIL, 2000L);
        pacer.record("a", OK, 3000L);
        assertEquals(0, pacer.consecutiveFailures("a"));
        pacer.record("a", FAIL, 4000L);
        pacer.record("a", FAIL, 5000L);
        assertFalse(pacer.isOpen("a", 6000L));
        assertTrue(pacer.allows("a", 6000L));
    }

    @Test
    public void statesAreIsolatedPerAppId() {
        GameReportPacer pacer = new GameReportPacer(2, 60_000L);
        pacer.record("a", FAIL, 1000L);
        pacer.record("a", FAIL, 2000L);
        assertFalse(pacer.allows("a", 3000L));
        assertTrue(pacer.allows("b", 3000L));
        // 前后空格归一到同一 appId，同样处于熔断
        assertFalse(pacer.allows(" a ", 3000L));
        pacer.record(" a ", OK, 4000L);
        assertTrue(pacer.allows("a", 5000L));
    }

    @Test
    public void resetAndResetAllClearState() {
        GameReportPacer pacer = new GameReportPacer(1, 60_000L);
        pacer.record("a", FAIL, 1000L);
        pacer.record("b", FAIL, 1000L);
        assertFalse(pacer.allows("a", 2000L));
        pacer.reset("a");
        assertTrue(pacer.allows("a", 2000L));
        assertFalse(pacer.allows("b", 2000L));
        pacer.resetAll();
        assertTrue(pacer.allows("b", 2000L));
        assertEquals(0, pacer.consecutiveFailures("b"));
    }

    @Test
    public void thresholdIsClampedAtLeastOne() {
        GameReportPacer pacer = new GameReportPacer(0, 5_000L);
        pacer.record("a", FAIL, 1000L);
        assertTrue(pacer.isOpen("a", 1000L));
        assertFalse(pacer.allows("a", 2000L));
    }

    @Test
    public void zeroCooldownDoesNotBlockForever() {
        GameReportPacer pacer = new GameReportPacer(1, 0L);
        pacer.record("a", FAIL, 1000L);
        // 冷却为 0：视为可立即半开试探
        assertFalse(pacer.isOpen("a", 1000L));
        assertTrue(pacer.allows("a", 1000L));
    }

    @Test
    public void anyNonSuccessOutcomeCountsAsFailure() {
        GameReportPacer pacer = new GameReportPacer(2, 60_000L);
        pacer.record("a", GameReportResultPolicy.Outcome.NETWORK, 1000L);
        pacer.record("a", GameReportResultPolicy.Outcome.RATE_LIMITED, 2000L);
        assertFalse(pacer.allows("a", 3000L));
    }

    @Test
    public void randomDelayMsStaysWithinBounds() {
        Random random = new Random(42L);
        for (int i = 0; i < 200; i++) {
            long d = GameReportPacer.randomDelayMs(random, 1000, 3000);
            assertTrue("delay=" + d, d >= 1000 && d <= 3000);
        }
        assertEquals(1000L, GameReportPacer.randomDelayMs(random, 1000, 1000));
        assertEquals(1000L, GameReportPacer.randomDelayMs(random, 1000, 500));
        assertEquals(0L, GameReportPacer.randomDelayMs(random, -5, -1));
        long nullRandom = GameReportPacer.randomDelayMs(null, 1000, 1000);
        assertEquals(1000L, nullRandom);
    }
}
