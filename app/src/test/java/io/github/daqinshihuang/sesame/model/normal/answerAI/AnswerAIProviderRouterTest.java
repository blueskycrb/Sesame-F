package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AnswerAIProviderRouterTest {

    private static final long T0 = 1_000_000L;

    @Test
    public void planFullOrder() {
        List<AnswerAIProviderRouter.Channel> plan =
                AnswerAIProviderRouter.plan(true, true, true, true);
        assertEquals(Arrays.asList(
                AnswerAIProviderRouter.Channel.LIBRARY,
                AnswerAIProviderRouter.Channel.CACHE,
                AnswerAIProviderRouter.Channel.AI,
                AnswerAIProviderRouter.Channel.BAIDU,
                AnswerAIProviderRouter.Channel.FIRST_OPTION), plan);
    }

    @Test
    public void planSkipsUnavailableChannels() {
        assertEquals(Arrays.asList(
                AnswerAIProviderRouter.Channel.FIRST_OPTION),
                AnswerAIProviderRouter.plan(false, false, false, false));
        assertEquals(Arrays.asList(
                AnswerAIProviderRouter.Channel.CACHE,
                AnswerAIProviderRouter.Channel.BAIDU,
                AnswerAIProviderRouter.Channel.FIRST_OPTION),
                AnswerAIProviderRouter.plan(false, true, false, true));
        assertEquals(Arrays.asList(
                AnswerAIProviderRouter.Channel.LIBRARY,
                AnswerAIProviderRouter.Channel.FIRST_OPTION),
                AnswerAIProviderRouter.plan(true, false, false, false));
    }

    @Test
    public void planIsUnmodifiable() {
        List<AnswerAIProviderRouter.Channel> plan =
                AnswerAIProviderRouter.plan(false, false, false, false);
        try {
            plan.add(AnswerAIProviderRouter.Channel.AI);
            throw new AssertionError("plan 应不可修改");
        } catch (UnsupportedOperationException expected) {
            // expected
        }
    }

    @Test
    public void providerKeyMapping() {
        assertEquals("custom", AnswerAIProviderRouter.providerKey(0));
        assertEquals("tongyi", AnswerAIProviderRouter.providerKey(1));
        assertEquals("gemini", AnswerAIProviderRouter.providerKey(2));
        assertEquals("custom", AnswerAIProviderRouter.providerKey(99));
    }

    @Test
    public void freshRouterAllowsEverything() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter();
        assertTrue(router.allows("custom", T0));
        assertEquals(AnswerAIProviderRouter.CircuitState.CLOSED, router.state("custom", T0));
    }

    @Test
    public void failuresBelowThresholdStayClosed() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(3, 60_000L, 300_000L);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0);
        router.record("custom", AnswerAIResultPolicy.Outcome.NETWORK, T0 + 1);
        assertEquals(AnswerAIProviderRouter.CircuitState.CLOSED, router.state("custom", T0 + 2));
        assertTrue(router.allows("custom", T0 + 2));
    }

    @Test
    public void thresholdOpensCircuitAndBlocks() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(3, 60_000L, 300_000L);
        router.record("tongyi", AnswerAIResultPolicy.Outcome.SERVER_BUSY, T0);
        router.record("tongyi", AnswerAIResultPolicy.Outcome.SERVER_BUSY, T0 + 1);
        router.record("tongyi", AnswerAIResultPolicy.Outcome.SERVER_BUSY, T0 + 2);
        assertEquals(AnswerAIProviderRouter.CircuitState.OPEN, router.state("tongyi", T0 + 3));
        assertFalse(router.allows("tongyi", T0 + 3));
        assertFalse(router.allows("tongyi", T0 + 59_999L));
    }

    @Test
    public void cooldownElapsedBecomesHalfOpen() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(1, 10_000L, 300_000L);
        router.record("custom", AnswerAIResultPolicy.Outcome.RATE_LIMITED, T0);
        assertEquals(AnswerAIProviderRouter.CircuitState.OPEN, router.state("custom", T0 + 9_999L));
        assertEquals(AnswerAIProviderRouter.CircuitState.HALF_OPEN, router.state("custom", T0 + 10_000L));
        assertTrue(router.allows("custom", T0 + 10_000L));
    }

    @Test
    public void halfOpenSuccessClosesCircuit() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(1, 10_000L, 300_000L);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0);
        assertTrue(router.allows("custom", T0 + 10_000L));
        router.record("custom", AnswerAIResultPolicy.Outcome.SUCCESS, T0 + 10_001L);
        assertEquals(AnswerAIProviderRouter.CircuitState.CLOSED,
                router.state("custom", T0 + 10_002L));
        assertTrue(router.allows("custom", T0 + 10_002L));
    }

    @Test
    public void halfOpenFailureReopensImmediately() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(3, 10_000L, 300_000L);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0 + 1);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0 + 2);
        long halfOpenAt = T0 + 10_002L;
        assertTrue(router.allows("custom", halfOpenAt));
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, halfOpenAt);
        assertEquals(AnswerAIProviderRouter.CircuitState.OPEN,
                router.state("custom", halfOpenAt + 1));
        assertFalse(router.allows("custom", halfOpenAt + 1));
    }

    @Test
    public void authFailureOpensWithLongCooldown() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(3, 10_000L, 300_000L);
        router.record("gemini", AnswerAIResultPolicy.Outcome.UNAUTHORIZED, T0);
        assertEquals(AnswerAIProviderRouter.CircuitState.OPEN, router.state("gemini", T0 + 1));
        assertFalse(router.allows("gemini", T0 + 10_000L));
        assertTrue(router.allows("gemini", T0 + 300_000L));
    }

    @Test
    public void badRequestOpensImmediately() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(3, 10_000L, 300_000L);
        router.record("custom", AnswerAIResultPolicy.Outcome.BAD_REQUEST, T0);
        assertEquals(AnswerAIProviderRouter.CircuitState.OPEN, router.state("custom", T0 + 1));
        assertFalse(router.allows("custom", T0 + 1));
    }

    @Test
    public void successResetsConsecutiveFailures() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(3, 10_000L, 300_000L);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0 + 1);
        router.record("custom", AnswerAIResultPolicy.Outcome.SUCCESS, T0 + 2);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0 + 3);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0 + 4);
        assertEquals(AnswerAIProviderRouter.CircuitState.CLOSED, router.state("custom", T0 + 5));
    }

    @Test
    public void providersAreIsolated() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(1, 10_000L, 300_000L);
        router.record("custom", AnswerAIResultPolicy.Outcome.TIMEOUT, T0);
        assertFalse(router.allows("custom", T0 + 1));
        assertTrue(router.allows("tongyi", T0 + 1));
        assertEquals(AnswerAIProviderRouter.CircuitState.CLOSED, router.state("tongyi", T0 + 1));
    }

    @Test
    public void nullOutcomeCountsAsFailure() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(1, 10_000L, 300_000L);
        router.record("custom", null, T0);
        assertEquals(AnswerAIProviderRouter.CircuitState.OPEN, router.state("custom", T0 + 1));
    }

    @Test
    public void forceOpenAndReset() {
        AnswerAIProviderRouter router = new AnswerAIProviderRouter(3, 10_000L, 300_000L);
        router.forceOpen("custom", T0);
        assertFalse(router.allows("custom", T0 + 1));
        router.reset("custom");
        assertTrue(router.allows("custom", T0 + 1));
        router.forceOpen("tongyi", T0);
        router.resetAll();
        assertTrue(router.allows("tongyi", T0 + 1));
    }
}
