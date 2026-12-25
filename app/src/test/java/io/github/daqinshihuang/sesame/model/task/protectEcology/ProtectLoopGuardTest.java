package io.github.daqinshihuang.sesame.model.task.protectEcology;

import org.junit.Test;

import static io.github.daqinshihuang.sesame.model.task.protectEcology.ProtectResultPolicy.Outcome;
import static org.junit.Assert.*;

public class ProtectLoopGuardTest {

    @Test
    public void roundBudgetStopsFurtherAttempts() {
        ProtectLoopGuard g = new ProtectLoopGuard(3, 10, 99);
        assertTrue(g.tryAttempt("a:1"));
        assertTrue(g.tryAttempt("a:2"));
        assertTrue(g.tryAttempt("a:3"));
        assertEquals(3, g.used());
        assertEquals(0, g.remainingBudget());
        assertFalse(g.tryAttempt("a:4"));
        assertEquals(ProtectLoopGuard.StopReason.BUDGET, g.stopReason());
        assertTrue(g.isStopped());
        assertEquals(3, g.used());
    }

    @Test
    public void perItemAttemptCapUsesDefaultWhenUnspecified() {
        ProtectLoopGuard g = new ProtectLoopGuard(100, 2, 99);
        assertTrue(g.tryAttempt("TREE:1"));
        assertTrue(g.tryAttempt("TREE:1"));
        assertFalse(g.tryAttempt("TREE:1"));
        assertEquals(2, g.attempts("TREE:1"));
        assertFalse(g.isStopped());
        assertTrue(g.tryAttempt("TREE:2"));
    }

    @Test
    public void explicitMaxAttemptsOverridesDefault() {
        ProtectLoopGuard g = new ProtectLoopGuard(100, 1, 99);
        assertTrue(g.tryAttempt("TREE:1", 3));
        assertTrue(g.tryAttempt("TREE:1", 3));
        assertTrue(g.tryAttempt("TREE:1", 3));
        assertFalse(g.tryAttempt("TREE:1", 3));
        assertEquals(3, g.attempts("TREE:1"));
        assertEquals(ProtectLoopGuard.StopReason.NONE, g.stopReason());
    }

    @Test
    public void nonPositiveMaxAttemptsRejectedWithoutConsumingBudget() {
        ProtectLoopGuard g = new ProtectLoopGuard(10, 3, 9);
        assertFalse(g.tryAttempt("x", 0));
        assertFalse(g.tryAttempt("x", -1));
        assertEquals(0, g.used());
        assertEquals(ProtectLoopGuard.StopReason.NONE, g.stopReason());
    }

    @Test
    public void claimDeduplicatesAcrossEntries() {
        ProtectLoopGuard g = new ProtectLoopGuard();
        assertTrue(g.claim("RESERVE", "1001"));
        assertFalse(g.claim("RESERVE", "1001"));
        assertTrue(g.isClaimed("RESERVE", "1001"));
        assertTrue(g.claim("BEACH", "1001"));
        assertFalse(g.isClaimed("RESERVE", "1002"));
    }

    @Test
    public void consecutiveFailuresTripBreaker() {
        ProtectLoopGuard g = new ProtectLoopGuard(100, 5, 3);
        g.record(Outcome.UNKNOWN);
        assertFalse(g.isStopped());
        g.record(Outcome.ENERGY_LACK);
        assertFalse(g.isStopped());
        g.record(Outcome.UNKNOWN);
        assertEquals(ProtectLoopGuard.StopReason.CONSECUTIVE_FAILURES, g.stopReason());
        assertEquals(3, g.consecutiveFailures());
        assertEquals(3, g.failureCount());
        assertFalse(g.tryAttempt("next"));
    }

    @Test
    public void successResetsFailureStreak() {
        ProtectLoopGuard g = new ProtectLoopGuard(100, 5, 3);
        g.record(Outcome.UNKNOWN);
        g.record(Outcome.UNKNOWN);
        g.record(Outcome.SUCCESS);
        assertEquals(0, g.consecutiveFailures());
        g.record(Outcome.UNKNOWN);
        g.record(Outcome.UNKNOWN);
        assertFalse(g.isStopped());
        assertTrue(g.tryAttempt("after"));
        assertEquals(1, g.successCount());
        assertEquals(4, g.failureCount());
    }

    @Test
    public void alreadyDoneAlsoResetsFailureStreak() {
        ProtectLoopGuard g = new ProtectLoopGuard(100, 5, 2);
        g.record(Outcome.UNKNOWN);
        g.record(Outcome.ALREADY_DONE);
        assertEquals(0, g.consecutiveFailures());
        assertFalse(g.isStopped());
    }

    @Test
    public void riskControlStopsRoundImmediately() {
        ProtectLoopGuard g = new ProtectLoopGuard();
        g.record(Outcome.RISK_CONTROL);
        assertTrue(g.isStopped());
        assertEquals(ProtectLoopGuard.StopReason.RISK_CONTROL, g.stopReason());
        assertFalse(g.tryAttempt("any"));
    }

    @Test
    public void serverBusyStopsRoundImmediately() {
        ProtectLoopGuard g = new ProtectLoopGuard();
        g.record(Outcome.SERVER_BUSY);
        assertTrue(g.isStopped());
        assertEquals(ProtectLoopGuard.StopReason.SERVER_BUSY, g.stopReason());
    }

    @Test
    public void manualStopAndNullOutcomeTreatedAsUnknown() {
        ProtectLoopGuard g = new ProtectLoopGuard(100, 5, 2);
        g.record(null);
        assertEquals(1, g.consecutiveFailures());
        g.stop();
        assertEquals(ProtectLoopGuard.StopReason.MANUAL, g.stopReason());
        g.record(Outcome.RISK_CONTROL);
        assertEquals(ProtectLoopGuard.StopReason.MANUAL, g.stopReason());
        assertFalse(g.tryAttempt("x"));
    }

    @Test
    public void resetRoundClearsEverything() {
        ProtectLoopGuard g = new ProtectLoopGuard(2, 1, 1);
        g.claim("RESERVE", "1001");
        g.tryAttempt("k");
        g.record(Outcome.UNKNOWN);
        assertEquals(ProtectLoopGuard.StopReason.CONSECUTIVE_FAILURES, g.stopReason());

        g.resetRound();
        assertEquals(ProtectLoopGuard.StopReason.NONE, g.stopReason());
        assertFalse(g.isStopped());
        assertEquals(0, g.used());
        assertEquals(0, g.attempts("k"));
        assertEquals(0, g.successCount());
        assertEquals(0, g.failureCount());
        assertTrue(g.claim("RESERVE", "1001"));
        assertTrue(g.tryAttempt("k"));
    }

    @Test
    public void defaultConstructorConstants() {
        ProtectLoopGuard g = new ProtectLoopGuard();
        assertEquals(ProtectLoopGuard.DEFAULT_ROUND_BUDGET, g.roundBudget());
        assertEquals(ProtectLoopGuard.DEFAULT_ROUND_BUDGET, g.remainingBudget());
    }
}
