package io.github.daqinshihuang.sesame.model.task.antStall;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class StallResultPolicyTest {

    private static JSONObject json(String s) throws Exception {
        return new JSONObject(s);
    }

    @Test
    public void successFlagIsSuccess() throws Exception {
        assertEquals(StallResultPolicy.Outcome.SUCCESS,
                StallResultPolicy.classify(json("{\"success\":true}")));
        assertEquals(StallResultPolicy.Outcome.SUCCESS,
                StallResultPolicy.classify(json("{\"isSuccess\":true}")));
    }

    @Test
    public void assistLimitCodesAreQuotaNotRisk() throws Exception {
        for (String code : new String[]{"600000027", "600000028", "600000029", "600000031"}) {
            JSONObject jo = json("{\"success\":false,\"code\":\"" + code + "\"}");
            assertEquals(code, StallResultPolicy.Outcome.QUOTA_LIMIT,
                    StallResultPolicy.classify(jo));
        }
        assertTrue(StallResultPolicy.isAssistLimitCode("600000027"));
        assertFalse(StallResultPolicy.isAssistLimitCode("600000010"));
    }

    @Test
    public void quotaBeatsSuccessFlag() throws Exception {
        assertEquals(StallResultPolicy.Outcome.QUOTA_LIMIT,
                StallResultPolicy.classify(json("{\"success\":true,\"code\":\"600000027\"}")));
    }

    @Test
    public void throwManureLimitIsQuota() throws Exception {
        assertEquals(StallResultPolicy.Outcome.QUOTA_LIMIT,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"resultCode\":\"B_OVER_LIMIT_COUNT_OF_THROW_FROM\"}")));
    }

    @Test
    public void riskControlCodes() throws Exception {
        assertEquals(StallResultPolicy.Outcome.RISK_CONTROL,
                StallResultPolicy.classify(json("{\"success\":false,\"resultCode\":\"1009\"}")));
        assertEquals(StallResultPolicy.Outcome.RISK_CONTROL,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"errorMessage\":\"请完成验证后继续\"}")));
    }

    @Test
    public void serverBusyIsBusyNotRetryableAndNotDayBlocked() throws Exception {
        JSONObject busy = json("{\"success\":false,\"errorMessage\":\"系统繁忙，请稍后再试。\"}");
        assertEquals(StallResultPolicy.Outcome.SERVER_BUSY, StallResultPolicy.classify(busy));
        assertEquals(StallResultPolicy.Outcome.SERVER_BUSY,
                StallResultPolicy.classify(json("{\"success\":false,\"resultCode\":\"102\"}")));
        assertFalse(StallResultPolicy.shouldStopDay(StallResultPolicy.Outcome.SERVER_BUSY));
        assertTrue(StallResultPolicy.shouldStopLoop(StallResultPolicy.Outcome.SERVER_BUSY));
    }

    @Test
    public void terminalCodes() throws Exception {
        assertEquals(StallResultPolicy.Outcome.TERMINAL,
                StallResultPolicy.classify(json("{\"success\":false,\"errorTip\":\"1004\"}")));
        assertEquals(StallResultPolicy.Outcome.TERMINAL,
                StallResultPolicy.classify(json("{\"success\":false,\"code\":\"600000010\"}")));
        assertEquals(StallResultPolicy.Outcome.TERMINAL,
                StallResultPolicy.classify(json("{\"success\":false,\"code\":\"600000015\"}")));
    }

    @Test
    public void unsupportedRpcCode() throws Exception {
        assertEquals(StallResultPolicy.Outcome.UNSUPPORTED,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"resultCode\":\"400000040\"}")));
    }

    @Test
    public void unregisteredFriend() throws Exception {
        assertEquals(StallResultPolicy.Outcome.UNREGISTERED,
                StallResultPolicy.classify(json("{\"userStatus\":\"UNREGISTER\"}")));
    }

    @Test
    public void idempotentBusinessResults() throws Exception {
        assertEquals(StallResultPolicy.Outcome.ALREADY_DONE,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"errorMessage\":\"该任务已领取\"}")));
        assertEquals(StallResultPolicy.Outcome.ALREADY_DONE,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"resultCode\":\"B_NOT_OPEN_SHOP\"}")));
        assertEquals(StallResultPolicy.Outcome.ALREADY_DONE,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"resultCode\":\"B_USER_SHOP_OPENING\"}")));
    }

    @Test
    public void retryableResults() throws Exception {
        assertEquals(StallResultPolicy.Outcome.RETRYABLE,
                StallResultPolicy.classify(json("{\"success\":false,\"resultCode\":\"3000\"}")));
        assertEquals(StallResultPolicy.Outcome.RETRYABLE,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"errorMessage\":\"系统异常，请稍后重试\"}")));
        assertEquals(StallResultPolicy.Outcome.RETRYABLE,
                StallResultPolicy.classify(json(
                        "{\"success\":false,\"retryable\":true}")));
    }

    @Test
    public void unknownAndNull() throws Exception {
        assertEquals(StallResultPolicy.Outcome.UNKNOWN,
                StallResultPolicy.classify(json("{}")));
        assertEquals(StallResultPolicy.Outcome.UNKNOWN,
                StallResultPolicy.classify((JSONObject) null));
    }

    @Test
    public void loopAndDayStopRules() throws Exception {
        assertTrue(StallResultPolicy.shouldStopLoop(StallResultPolicy.Outcome.QUOTA_LIMIT));
        assertTrue(StallResultPolicy.shouldStopLoop(StallResultPolicy.Outcome.RISK_CONTROL));
        assertTrue(StallResultPolicy.shouldStopLoop(StallResultPolicy.Outcome.TERMINAL));
        assertFalse(StallResultPolicy.shouldStopLoop(StallResultPolicy.Outcome.RETRYABLE));
        assertFalse(StallResultPolicy.shouldStopLoop(StallResultPolicy.Outcome.UNREGISTERED));
        assertFalse(StallResultPolicy.shouldStopLoop(StallResultPolicy.Outcome.ALREADY_DONE));
        assertTrue(StallResultPolicy.shouldStopDay(StallResultPolicy.Outcome.QUOTA_LIMIT));
        assertFalse(StallResultPolicy.shouldStopDay(StallResultPolicy.Outcome.RISK_CONTROL));
        assertFalse(StallResultPolicy.shouldStopDay(StallResultPolicy.Outcome.RETRYABLE));
    }

    @Test
    public void successLikeOnlySuccessAndAlreadyDone() throws Exception {
        assertTrue(StallResultPolicy.isSuccessLike(StallResultPolicy.Outcome.SUCCESS));
        assertTrue(StallResultPolicy.isSuccessLike(StallResultPolicy.Outcome.ALREADY_DONE));
        assertFalse(StallResultPolicy.isSuccessLike(StallResultPolicy.Outcome.UNKNOWN));
        assertTrue(StallResultPolicy.canRetry(StallResultPolicy.Outcome.RETRYABLE));
        assertFalse(StallResultPolicy.canRetry(StallResultPolicy.Outcome.SERVER_BUSY));
    }

    @Test
    public void retryDelayGrowsAndCaps() throws Exception {
        assertEquals(2_000L, StallResultPolicy.retryDelayMs(1));
        assertEquals(4_000L, StallResultPolicy.retryDelayMs(2));
        assertEquals(8_000L, StallResultPolicy.retryDelayMs(3));
        assertEquals(16_000L, StallResultPolicy.retryDelayMs(4));
        assertEquals(30_000L, StallResultPolicy.retryDelayMs(5));
        assertEquals(30_000L, StallResultPolicy.retryDelayMs(50));
    }

    @Test
    public void codeAndDescExtractionPreferResultCode() throws Exception {
        JSONObject jo = json("{\"resultCode\":\"600000027\",\"code\":\"OTHER\","
                + "\"desc\":\"今日助力他人次数上限\"}");
        assertEquals("600000027", StallResultPolicy.codeOf(jo));
        assertEquals("今日助力他人次数上限", StallResultPolicy.descOf(jo));
        assertEquals("", StallResultPolicy.codeOf(null));
    }
}
