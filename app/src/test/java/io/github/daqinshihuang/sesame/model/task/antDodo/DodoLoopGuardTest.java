package io.github.daqinshihuang.sesame.model.task.antDodo;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DodoLoopGuardTest {

    @Test
    public void beginRoundCapsOuterRounds() {
        DodoLoopGuard g = new DodoLoopGuard(50, 3, 3);
        assertTrue(g.beginRound());
        assertTrue(g.beginRound());
        assertTrue(g.beginRound());
        assertEquals(3, g.rounds());
        assertFalse(g.beginRound());
        assertTrue(g.isStopped());
        assertEquals(DodoLoopGuard.StopReason.MAX_ROUNDS, g.stopReason());
    }

    @Test
    public void requestBudgetCapsTotalRequests() {
        DodoLoopGuard g = new DodoLoopGuard(2, 5, 3);
        assertTrue(g.tryRequest());
        assertTrue(g.tryRequest());
        assertFalse(g.tryRequest());
        assertEquals(2, g.used());
        assertEquals(0, g.remainingBudget());
        assertEquals(DodoLoopGuard.StopReason.BUDGET, g.stopReason());
    }

    @Test
    public void perKeyAttemptsAreLimited() {
        DodoLoopGuard g = new DodoLoopGuard(10, 5, 3);
        assertTrue(g.tryRequest("propA", 2));
        assertTrue(g.tryRequest("propA", 2));
        assertFalse(g.tryRequest("propA", 2));
        assertEquals(2, g.attempts("propA"));
        assertEquals(2, g.used());
        // 其他 key 仍然可请求
        assertTrue(g.tryRequest("propB", 2));
        assertEquals(3, g.used());
    }

    @Test
    public void claimDeduplicatesAcrossEntries() {
        DodoLoopGuard g = new DodoLoopGuard();
        assertTrue(g.claim("prop", "p1"));
        assertFalse(g.claim("prop", "p1"));
        assertTrue(g.isClaimed("prop", "p1"));
        assertFalse(g.isClaimed("prop", "p2"));
        assertTrue(g.claim("other", "p1"));
    }

    @Test
    public void riskControlStopsImmediately() {
        DodoLoopGuard g = new DodoLoopGuard();
        g.record(DodoResultPolicy.Outcome.RISK_CONTROL);
        assertTrue(g.isStopped());
        assertEquals(DodoLoopGuard.StopReason.RISK_CONTROL, g.stopReason());
        assertFalse(g.tryRequest());
        assertFalse(g.beginRound());
    }

    @Test
    public void serverBusyStopsImmediately() {
        DodoLoopGuard g = new DodoLoopGuard();
        g.record(DodoResultPolicy.Outcome.SERVER_BUSY);
        assertEquals(DodoLoopGuard.StopReason.SERVER_BUSY, g.stopReason());
        assertFalse(g.tryRequest());
    }

    @Test
    public void consecutiveFailuresStop() {
        DodoLoopGuard g = new DodoLoopGuard(10, 5, 3);
        g.record(DodoResultPolicy.Outcome.RETRYABLE);
        g.record(DodoResultPolicy.Outcome.UNKNOWN);
        assertFalse(g.isStopped());
        assertEquals(2, g.consecutiveFailures());
        g.record(DodoResultPolicy.Outcome.RETRYABLE);
        assertTrue(g.isStopped());
        assertEquals(DodoLoopGuard.StopReason.CONSECUTIVE_FAILURES, g.stopReason());
    }

    @Test
    public void successResetsConsecutiveFailures() {
        DodoLoopGuard g = new DodoLoopGuard(10, 5, 3);
        g.record(DodoResultPolicy.Outcome.RETRYABLE);
        g.record(DodoResultPolicy.Outcome.RETRYABLE);
        g.record(DodoResultPolicy.Outcome.SUCCESS);
        assertEquals(0, g.consecutiveFailures());
        g.record(DodoResultPolicy.Outcome.RETRYABLE);
        assertFalse(g.isStopped());
        assertEquals(1, g.successCount());
        assertEquals(3, g.failureCount());
    }

    @Test
    public void alreadyDoneCountsAsSuccess() {
        DodoLoopGuard g = new DodoLoopGuard();
        g.record(DodoResultPolicy.Outcome.ALREADY_DONE);
        assertEquals(1, g.successCount());
        assertEquals(0, g.failureCount());
        assertEquals(0, g.consecutiveFailures());
    }

    @Test
    public void noProgressDetectionStopsRepeatedSignature() {
        DodoLoopGuard g = new DodoLoopGuard(50, 8, 3);
        assertTrue(g.noteIteration("holds=2"));
        assertTrue(g.noteIteration("holds=2"));
        assertFalse(g.noteIteration("holds=2"));
        assertEquals(DodoLoopGuard.StopReason.NO_PROGRESS, g.stopReason());
        assertFalse(g.tryRequest());
    }

    @Test
    public void changedSignatureResetsRepeatCounter() {
        DodoLoopGuard g = new DodoLoopGuard(50, 10, 3, 3, 2);
        assertTrue(g.noteIteration("a"));
        assertTrue(g.noteIteration("b"));
        assertTrue(g.noteIteration("a"));
        assertTrue(g.noteIteration("b"));
        assertFalse(g.noteIteration("b"));
        assertEquals(DodoLoopGuard.StopReason.NO_PROGRESS, g.stopReason());
    }

    @Test
    public void nullOutcomeIsTreatedAsFailure() {
        DodoLoopGuard g = new DodoLoopGuard();
        g.record(null);
        assertEquals(1, g.failureCount());
        assertFalse(g.isStopped());
    }

    @Test
    public void manualStopBlocksFurtherWork() {
        DodoLoopGuard g = new DodoLoopGuard();
        g.stop();
        assertEquals(DodoLoopGuard.StopReason.MANUAL, g.stopReason());
        assertFalse(g.tryRequest());
        assertFalse(g.beginRound());
        assertFalse(g.noteIteration("x"));
    }

    @Test
    public void resetRoundRestoresAllState() {
        DodoLoopGuard g = new DodoLoopGuard(5, 2, 2);
        assertTrue(g.beginRound());
        assertTrue(g.tryRequest("k", 3));
        g.record(DodoResultPolicy.Outcome.RISK_CONTROL);
        g.claim("s", "id");
        assertTrue(g.isStopped());

        g.resetRound();
        assertFalse(g.isStopped());
        assertEquals(DodoLoopGuard.StopReason.NONE, g.stopReason());
        assertEquals(0, g.used());
        assertEquals(0, g.rounds());
        assertEquals(0, g.attempts("k"));
        assertTrue(g.claim("s", "id"));
        assertTrue(g.beginRound());
    }
}
