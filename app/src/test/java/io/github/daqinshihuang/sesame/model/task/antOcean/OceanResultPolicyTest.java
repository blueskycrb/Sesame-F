package io.github.daqinshihuang.sesame.model.task.antOcean;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class OceanResultPolicyTest {

    @Test
    public void nullInputIsUnknown() {
        assertEquals(OceanResultPolicy.Outcome.UNKNOWN, OceanResultPolicy.classify(null));
        assertEquals(OceanResultPolicy.Outcome.UNKNOWN, OceanResultPolicy.classify(null, null));
        assertEquals(OceanResultPolicy.Outcome.UNKNOWN, OceanResultPolicy.classify("", ""));
    }

    @Test
    public void successCodesAndFlag() throws Exception {
        assertEquals(OceanResultPolicy.Outcome.SUCCESS, OceanResultPolicy.classify("SUCCESS", ""));
        assertEquals(OceanResultPolicy.Outcome.SUCCESS, OceanResultPolicy.classify("100", ""));
        assertEquals(OceanResultPolicy.Outcome.SUCCESS, OceanResultPolicy.classify("200", "过程正常"));
        assertEquals(OceanResultPolicy.Outcome.SUCCESS,
                OceanResultPolicy.classify(new JSONObject().put("resultCode", "SUCCESS")));
        assertEquals(OceanResultPolicy.Outcome.SUCCESS,
                OceanResultPolicy.classify(new JSONObject().put("resultCode", 200)));
        assertEquals(OceanResultPolicy.Outcome.SUCCESS,
                OceanResultPolicy.classify(new JSONObject().put("success", true)));
    }

    @Test
    public void riskControlTakesPriority() throws Exception {
        assertEquals(OceanResultPolicy.Outcome.RISK_CONTROL, OceanResultPolicy.classify("1009", ""));
        assertEquals(OceanResultPolicy.Outcome.RISK_CONTROL, OceanResultPolicy.classify("600000027", ""));
        assertEquals(OceanResultPolicy.Outcome.RISK_CONTROL, OceanResultPolicy.classify("FAIL", "请验证后继续"));
        assertEquals(OceanResultPolicy.Outcome.RISK_CONTROL, OceanResultPolicy.classify("FAIL", "人气太旺"));
        assertEquals(OceanResultPolicy.Outcome.RISK_CONTROL, OceanResultPolicy.classify("FAIL", "操作过于频繁"));
        // 即使 success=true 也按风控处理
        assertEquals(OceanResultPolicy.Outcome.RISK_CONTROL,
                OceanResultPolicy.classify(new JSONObject().put("success", true).put("resultCode", "1009")));
    }

    @Test
    public void alreadyDoneIsIdempotent() throws Exception {
        assertEquals(OceanResultPolicy.Outcome.ALREADY_DONE, OceanResultPolicy.classify("ALREADY_DONE", ""));
        assertEquals(OceanResultPolicy.Outcome.ALREADY_DONE, OceanResultPolicy.classify("DUPLICATE", ""));
        assertEquals(OceanResultPolicy.Outcome.ALREADY_DONE, OceanResultPolicy.classify("FAIL", "已领取"));
        assertEquals(OceanResultPolicy.Outcome.ALREADY_DONE, OceanResultPolicy.classify("FAIL", "该海域已清理"));
        assertEquals(OceanResultPolicy.Outcome.ALREADY_DONE, OceanResultPolicy.classify("FAIL", "无法重复领取"));
        assertEquals(OceanResultPolicy.Outcome.ALREADY_DONE,
                OceanResultPolicy.classify(new JSONObject().put("success", false).put("resultDesc", "已领取")));
    }

    @Test
    public void quotaLimitTextsAndCodes() {
        assertEquals(OceanResultPolicy.Outcome.QUOTA_LIMIT, OceanResultPolicy.classify("QUOTA_FULL", ""));
        assertEquals(OceanResultPolicy.Outcome.QUOTA_LIMIT, OceanResultPolicy.classify("LIMIT_EXCEEDED", ""));
        assertEquals(OceanResultPolicy.Outcome.QUOTA_LIMIT, OceanResultPolicy.classify("FAIL", "已达到上限"));
        assertEquals(OceanResultPolicy.Outcome.QUOTA_LIMIT, OceanResultPolicy.classify("FAIL", "今日次数已用完"));
        assertEquals(OceanResultPolicy.Outcome.QUOTA_LIMIT, OceanResultPolicy.classify("FAIL", "次数不足"));
        assertEquals(OceanResultPolicy.Outcome.QUOTA_LIMIT, OceanResultPolicy.classify("FAIL", "今日已满"));
    }

    @Test
    public void serverBusy() {
        assertEquals(OceanResultPolicy.Outcome.SERVER_BUSY, OceanResultPolicy.classify("102", ""));
        assertEquals(OceanResultPolicy.Outcome.SERVER_BUSY, OceanResultPolicy.classify("FAIL", "系统繁忙"));
        assertEquals(OceanResultPolicy.Outcome.SERVER_BUSY, OceanResultPolicy.classify("FAIL", "服务器正在开小差"));
    }

    @Test
    public void retryableTransientFailures() throws Exception {
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE, OceanResultPolicy.classify("SYSTEM_ERROR", ""));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE, OceanResultPolicy.classify("TIMEOUT", ""));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE, OceanResultPolicy.classify("NETWORK_ERROR", ""));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE, OceanResultPolicy.classify("FAIL", "网络异常"));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE, OceanResultPolicy.classify("FAIL", "请求超时"));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE, OceanResultPolicy.classify("FAIL", "请稍后重试"));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE, OceanResultPolicy.classify("REMOTE_INVOKE_EXCEPTION", ""));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE,
                OceanResultPolicy.classify(new JSONObject().put("resultCode", "X").put("retryable", true)));
        assertEquals(OceanResultPolicy.Outcome.RETRYABLE,
                OceanResultPolicy.classify(new JSONObject().put("resultCode", "X").put("retriable", true)));
    }

    @Test
    public void unknownFailure() throws Exception {
        assertEquals(OceanResultPolicy.Outcome.UNKNOWN, OceanResultPolicy.classify("SOME_NEW_CODE", "奇怪错误"));
        assertEquals(OceanResultPolicy.Outcome.UNKNOWN,
                OceanResultPolicy.classify(new JSONObject().put("success", false).put("resultCode", "WHATEVER")));
    }

    @Test
    public void helperPredicates() {
        assertTrue(OceanResultPolicy.isSuccessLike(OceanResultPolicy.Outcome.SUCCESS));
        assertTrue(OceanResultPolicy.isSuccessLike(OceanResultPolicy.Outcome.ALREADY_DONE));
        assertFalse(OceanResultPolicy.isSuccessLike(OceanResultPolicy.Outcome.RETRYABLE));
        assertFalse(OceanResultPolicy.isSuccessLike(null));

        assertTrue(OceanResultPolicy.shouldStopLoop(OceanResultPolicy.Outcome.QUOTA_LIMIT));
        assertTrue(OceanResultPolicy.shouldStopLoop(OceanResultPolicy.Outcome.RISK_CONTROL));
        assertTrue(OceanResultPolicy.shouldStopLoop(OceanResultPolicy.Outcome.SERVER_BUSY));
        assertFalse(OceanResultPolicy.shouldStopLoop(OceanResultPolicy.Outcome.SUCCESS));
        assertFalse(OceanResultPolicy.shouldStopLoop(OceanResultPolicy.Outcome.RETRYABLE));
        assertFalse(OceanResultPolicy.shouldStopLoop(OceanResultPolicy.Outcome.ALREADY_DONE));

        assertTrue(OceanResultPolicy.canRetry(OceanResultPolicy.Outcome.RETRYABLE));
        assertFalse(OceanResultPolicy.canRetry(OceanResultPolicy.Outcome.UNKNOWN));
        assertFalse(OceanResultPolicy.canRetry(OceanResultPolicy.Outcome.RISK_CONTROL));
    }

    @Test
    public void transientSystemErrorMatchesLegacySemantics() throws Exception {
        assertTrue(OceanResultPolicy.isTransientSystemError(new JSONObject()
                .put("success", false).put("resultCode", "SYSTEM_ERROR").put("retryable", true)));
        assertFalse(OceanResultPolicy.isTransientSystemError(new JSONObject()
                .put("success", false).put("resultCode", "SYSTEM_ERROR")));
        assertFalse(OceanResultPolicy.isTransientSystemError(new JSONObject()
                .put("success", true).put("resultCode", "SYSTEM_ERROR").put("retryable", true)));
        assertFalse(OceanResultPolicy.isTransientSystemError(null));
    }

    @Test
    public void retryDelayIsExponentialAndCapped() {
        assertEquals(5_000L, OceanResultPolicy.retryDelayMs(1));
        assertEquals(10_000L, OceanResultPolicy.retryDelayMs(2));
        assertEquals(20_000L, OceanResultPolicy.retryDelayMs(3));
        assertEquals(40_000L, OceanResultPolicy.retryDelayMs(4));
        assertEquals(60_000L, OceanResultPolicy.retryDelayMs(5));
        assertEquals(60_000L, OceanResultPolicy.retryDelayMs(100));
        assertEquals(5_000L, OceanResultPolicy.retryDelayMs(0));
        assertEquals(5_000L, OceanResultPolicy.retryDelayMs(-3));
    }
}
