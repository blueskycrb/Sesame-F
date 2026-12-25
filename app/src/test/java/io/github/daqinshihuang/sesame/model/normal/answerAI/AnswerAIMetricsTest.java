package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class AnswerAIMetricsTest {

    @Test
    public void emptySummary() {
        assertEquals("AI答统计：无数据", new AnswerAIMetrics().summary());
    }

    @Test
    public void recordSuccessAndFailure() {
        AnswerAIMetrics m = new AnswerAIMetrics();
        m.record("ai", true, 120L);
        m.record("ai", false, 80L);
        assertEquals(2L, m.calls("ai"));
        assertEquals(1L, m.successes("ai"));
        assertEquals(1L, m.failures("ai"));
        assertEquals(200L, m.costMs("ai"));
        assertEquals(0.5d, m.successRate("ai"), 0.0001d);
        assertEquals(2L, m.totalCalls());
    }

    @Test
    public void recordByOutcomeOnlySuccessCountsAsSuccess() {
        AnswerAIMetrics m = new AnswerAIMetrics();
        m.record("baidu", AnswerAIResultPolicy.Outcome.SUCCESS, 10L);
        m.record("baidu", AnswerAIResultPolicy.Outcome.EMPTY, 10L);
        m.record("baidu", AnswerAIResultPolicy.Outcome.INVALID_INDEX, 10L);
        assertEquals(3L, m.calls("baidu"));
        assertEquals(1L, m.successes("baidu"));
        assertEquals(2L, m.failures("baidu"));
    }

    @Test
    public void skipCountsByPhaseAndReason() {
        AnswerAIMetrics m = new AnswerAIMetrics();
        m.skip("ai", "circuit");
        m.skip("ai", "circuit");
        m.skip("ai", "budget");
        assertEquals(3L, m.skips("ai"));
        assertEquals(2, m.skipReasonCount("ai", "circuit"));
        assertEquals(1, m.skipReasonCount("ai", "budget"));
        assertEquals(0, m.skipReasonCount("baidu", "budget"));
        assertEquals(0L, m.calls("ai"));
    }

    @Test
    public void summaryContainsAllPhases() {
        AnswerAIMetrics m = new AnswerAIMetrics();
        m.record("library", true, 0L);
        m.record("ai", true, 300L);
        m.skip("ai", "budget");
        String s = m.summary();
        assertTrue(s.startsWith("AI答统计："));
        assertTrue(s.contains("library 1次/成功1/失败0/跳过0/0ms"));
        assertTrue(s.contains("ai 1次/成功1/失败0/跳过1/300ms"));
    }

    @Test
    public void resetClearsEverything() {
        AnswerAIMetrics m = new AnswerAIMetrics();
        m.record("ai", true, 10L);
        m.skip("ai", "budget");
        m.reset();
        assertEquals(0L, m.calls("ai"));
        assertEquals(0L, m.skips("ai"));
        assertEquals(0, m.skipReasonCount("ai", "budget"));
        assertEquals("AI答统计：无数据", m.summary());
    }

    @Test
    public void negativeCostIgnoredAndUnknownPhaseZero() {
        AnswerAIMetrics m = new AnswerAIMetrics();
        m.record("ai", true, -5L);
        assertEquals(0L, m.costMs("ai"));
        assertEquals(0L, m.calls("missing"));
        assertEquals(0L, m.successes("missing"));
        assertEquals(0L, m.failures("missing"));
        assertEquals(0L, m.skips("missing"));
        assertEquals(0L, m.costMs("missing"));
        assertEquals(0d, m.successRate("missing"), 0.0001d);
    }
}
