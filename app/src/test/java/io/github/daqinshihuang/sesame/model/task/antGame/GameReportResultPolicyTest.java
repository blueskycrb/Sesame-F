package io.github.daqinshihuang.sesame.model.task.antGame;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GameReportResultPolicyTest {

    @Test
    public void jsonCodeOneIsSuccess() {
        assertEquals(GameReportResultPolicy.Outcome.SUCCESS,
                GameReportResultPolicy.classify(200, "{\"code\":1,\"data\":{\"token\":\"t\"}}"));
        assertEquals(GameReportResultPolicy.Outcome.SUCCESS,
                GameReportResultPolicy.classify(0, "{\"code\":1}"));
    }

    @Test
    public void jsonSuccessTrueIsSuccess() {
        assertEquals(GameReportResultPolicy.Outcome.SUCCESS,
                GameReportResultPolicy.classify(200, "{\"success\":true}"));
    }

    @Test
    public void httpStatusMapping() {
        assertEquals(GameReportResultPolicy.Outcome.TOKEN_INVALID,
                GameReportResultPolicy.classify(401, ""));
        assertEquals(GameReportResultPolicy.Outcome.TOKEN_INVALID,
                GameReportResultPolicy.classify(403, "forbidden"));
        assertEquals(GameReportResultPolicy.Outcome.RATE_LIMITED,
                GameReportResultPolicy.classify(429, ""));
        assertEquals(GameReportResultPolicy.Outcome.SERVER_BUSY,
                GameReportResultPolicy.classify(500, "{\"code\":1}"));
        assertEquals(GameReportResultPolicy.Outcome.SERVER_BUSY,
                GameReportResultPolicy.classify(503, ""));
        assertEquals(GameReportResultPolicy.Outcome.INVALID_REQUEST,
                GameReportResultPolicy.classify(400, ""));
        assertEquals(GameReportResultPolicy.Outcome.INVALID_REQUEST,
                GameReportResultPolicy.classify(404, ""));
        assertEquals(GameReportResultPolicy.Outcome.INVALID_REQUEST,
                GameReportResultPolicy.classify(405, ""));
    }

    @Test
    public void riskControlKeywords() {
        assertEquals(GameReportResultPolicy.Outcome.RISK_CONTROL,
                GameReportResultPolicy.classify(200, "<html>请完成安全验证</html>"));
        assertEquals(GameReportResultPolicy.Outcome.RISK_CONTROL,
                GameReportResultPolicy.classify(200, "{\"msg\":\"captcha required\"}"));
    }

    @Test
    public void rateLimitKeywords() {
        assertEquals(GameReportResultPolicy.Outcome.RATE_LIMITED,
                GameReportResultPolicy.classify(200, "操作过于频繁，请稍后再试"));
        assertEquals(GameReportResultPolicy.Outcome.RATE_LIMITED,
                GameReportResultPolicy.classify(200, "Too Many Requests"));
    }

    @Test
    public void tokenInvalidKeywords() {
        assertEquals(GameReportResultPolicy.Outcome.TOKEN_INVALID,
                GameReportResultPolicy.classify(200, "{\"msg\":\"token expired\"}"));
        assertEquals(GameReportResultPolicy.Outcome.TOKEN_INVALID,
                GameReportResultPolicy.classify(200, "未登录"));
        assertEquals(GameReportResultPolicy.Outcome.TOKEN_INVALID,
                GameReportResultPolicy.classify(200, "UNAUTHORIZED"));
    }

    @Test
    public void unknownAndEmptyBodies() {
        assertEquals(GameReportResultPolicy.Outcome.UNKNOWN,
                GameReportResultPolicy.classify(200, null));
        assertEquals(GameReportResultPolicy.Outcome.UNKNOWN,
                GameReportResultPolicy.classify(200, "   "));
        assertEquals(GameReportResultPolicy.Outcome.UNKNOWN,
                GameReportResultPolicy.classify(200, "{\"code\":2,\"msg\":\"fail\"}"));
        assertEquals(GameReportResultPolicy.Outcome.UNKNOWN,
                GameReportResultPolicy.classify(200, "ok"));
    }

    @Test
    public void outcomeHelpers() {
        assertTrue(GameReportResultPolicy.isSuccess(GameReportResultPolicy.Outcome.SUCCESS));
        assertFalse(GameReportResultPolicy.isSuccess(GameReportResultPolicy.Outcome.UNKNOWN));
        assertTrue(GameReportResultPolicy.shouldClearToken(GameReportResultPolicy.Outcome.TOKEN_INVALID));
        assertFalse(GameReportResultPolicy.shouldClearToken(GameReportResultPolicy.Outcome.RISK_CONTROL));
        assertFalse(GameReportResultPolicy.shouldClearToken(GameReportResultPolicy.Outcome.SUCCESS));
    }

    @Test
    public void retryableOnlyForTransientFailures() {
        assertTrue(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.SERVER_BUSY));
        assertTrue(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.NETWORK));
        assertTrue(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.RATE_LIMITED));
        assertFalse(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.UNKNOWN));
        assertFalse(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.RISK_CONTROL));
        assertFalse(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.INVALID_REQUEST));
        assertFalse(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.TOKEN_INVALID));
        assertFalse(GameReportResultPolicy.retryable(GameReportResultPolicy.Outcome.SUCCESS));
    }

    @Test
    public void backoffGrowsExponentiallyAndCaps() {
        assertEquals(800L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.SERVER_BUSY, 0));
        assertEquals(1600L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.SERVER_BUSY, 1));
        assertEquals(3200L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.SERVER_BUSY, 2));
        assertEquals(6400L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.SERVER_BUSY, 3));
        assertEquals(8000L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.SERVER_BUSY, 10));

        assertEquals(1000L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.NETWORK, 0));
        assertEquals(10000L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.NETWORK, 9));

        assertEquals(1500L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.RATE_LIMITED, 0));
        assertEquals(30000L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.RATE_LIMITED, 9));

        assertEquals(600L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.UNKNOWN, 0));
        assertEquals(4000L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.UNKNOWN, 9));
    }

    @Test
    public void backoffZeroForNonRetryableOrInvalidInput() {
        assertEquals(0L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.SUCCESS, 0));
        assertEquals(0L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.TOKEN_INVALID, 0));
        assertEquals(0L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.RISK_CONTROL, 0));
        assertEquals(0L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.INVALID_REQUEST, 0));
        assertEquals(0L, GameReportResultPolicy.backoffMs(null, 0));
        assertEquals(0L, GameReportResultPolicy.backoffMs(GameReportResultPolicy.Outcome.SERVER_BUSY, -1));
    }

    @Test
    public void bodyClassificationDirectly() {
        assertEquals(GameReportResultPolicy.Outcome.SUCCESS,
                GameReportResultPolicy.classifyBody("{\"code\":1}"));
        assertEquals(GameReportResultPolicy.Outcome.UNKNOWN,
                GameReportResultPolicy.classifyBody(null));
    }
}
