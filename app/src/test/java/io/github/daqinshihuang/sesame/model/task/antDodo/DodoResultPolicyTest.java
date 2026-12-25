package io.github.daqinshihuang.sesame.model.task.antDodo;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class DodoResultPolicyTest {

    @Test
    public void successCodes() throws Exception {
        assertEquals(DodoResultPolicy.Outcome.SUCCESS, DodoResultPolicy.classify("SUCCESS", ""));
        assertEquals(DodoResultPolicy.Outcome.SUCCESS, DodoResultPolicy.classify("200", ""));
        assertEquals(DodoResultPolicy.Outcome.SUCCESS, DodoResultPolicy.classify("100", ""));
        JSONObject jo = new JSONObject();
        jo.put("success", true);
        assertEquals(DodoResultPolicy.Outcome.SUCCESS, DodoResultPolicy.classify(jo));
    }

    @Test
    public void riskControlTakesPriority() throws Exception {
        assertEquals(DodoResultPolicy.Outcome.RISK_CONTROL, DodoResultPolicy.classify("1009", ""));
        assertEquals(DodoResultPolicy.Outcome.RISK_CONTROL,
                DodoResultPolicy.classify("", "请完成验证后继续"));
        assertEquals(DodoResultPolicy.Outcome.RISK_CONTROL,
                DodoResultPolicy.classify("", "当前人气太旺，请稍后再试"));
        JSONObject jo = new JSONObject();
        jo.put("resultCode", "1009");
        assertEquals(DodoResultPolicy.Outcome.RISK_CONTROL, DodoResultPolicy.classify(jo));
    }

    @Test
    public void alreadyDoneIsSuccessLike() {
        assertEquals(DodoResultPolicy.Outcome.ALREADY_DONE,
                DodoResultPolicy.classify("", "奖励已领取"));
        assertEquals(DodoResultPolicy.Outcome.ALREADY_DONE,
                DodoResultPolicy.classify("", "无法重复领取"));
        assertEquals(DodoResultPolicy.Outcome.ALREADY_DONE,
                DodoResultPolicy.classify("", "今日卡片已抽完"));
        assertEquals(DodoResultPolicy.Outcome.ALREADY_DONE,
                DodoResultPolicy.classify("ALREADY_DONE", ""));
        assertTrue(DodoResultPolicy.isSuccessLike(DodoResultPolicy.Outcome.ALREADY_DONE));
    }

    @Test
    public void quotaFullClassification() {
        assertEquals(DodoResultPolicy.Outcome.QUOTA_FULL,
                DodoResultPolicy.classify("", "今日抽卡次数已用完"));
        assertEquals(DodoResultPolicy.Outcome.QUOTA_FULL,
                DodoResultPolicy.classify("", "已达今日上限"));
        assertEquals(DodoResultPolicy.Outcome.QUOTA_FULL,
                DodoResultPolicy.classify("LIMIT_EXCEEDED", ""));
        assertEquals(DodoResultPolicy.Outcome.QUOTA_FULL,
                DodoResultPolicy.classify("", "次数已满"));
    }

    @Test
    public void serverBusyClassification() {
        assertEquals(DodoResultPolicy.Outcome.SERVER_BUSY, DodoResultPolicy.classify("102", ""));
        assertEquals(DodoResultPolicy.Outcome.SERVER_BUSY,
                DodoResultPolicy.classify("", "服务器正在开小差"));
        assertEquals(DodoResultPolicy.Outcome.SERVER_BUSY,
                DodoResultPolicy.classify("", "系统繁忙，请稍后再试"));
    }

    @Test
    public void retryableClassification() {
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("SYSTEM_ERROR", ""));
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("TIMEOUT", ""));
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("NETWORK_ERROR", ""));
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("504", ""));
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("", "网络异常"));
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("", "请求超时"));
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("", "并发冲突"));
        assertEquals(DodoResultPolicy.Outcome.RETRYABLE, DodoResultPolicy.classify("", "系统异常，请稍后重试"));
    }

    @Test
    public void unknownClassification() throws Exception {
        assertEquals(DodoResultPolicy.Outcome.UNKNOWN, DodoResultPolicy.classify(null, null));
        assertEquals(DodoResultPolicy.Outcome.UNKNOWN, DodoResultPolicy.classify("", ""));
        assertEquals(DodoResultPolicy.Outcome.UNKNOWN, DodoResultPolicy.classify("B_NOT_OPEN", "业务冲突"));
        assertEquals(DodoResultPolicy.Outcome.UNKNOWN, DodoResultPolicy.classify((JSONObject) null));
        assertEquals(DodoResultPolicy.Outcome.UNKNOWN, DodoResultPolicy.classify(new JSONObject()));
    }

    @Test
    public void transientSystemErrorMatchesLegacySemantics() throws Exception {
        JSONObject transientErr = new JSONObject();
        transientErr.put("success", false);
        transientErr.put("resultCode", "SYSTEM_ERROR");
        transientErr.put("retryable", true);
        assertTrue(DodoResultPolicy.isTransientSystemError(transientErr));

        JSONObject notRetryable = new JSONObject();
        notRetryable.put("success", false);
        notRetryable.put("resultCode", "SYSTEM_ERROR");
        notRetryable.put("retryable", false);
        assertFalse(DodoResultPolicy.isTransientSystemError(notRetryable));

        JSONObject success = new JSONObject();
        success.put("success", true);
        success.put("resultCode", "SYSTEM_ERROR");
        success.put("retryable", true);
        assertFalse(DodoResultPolicy.isTransientSystemError(success));
        assertFalse(DodoResultPolicy.isTransientSystemError(null));
    }

    @Test
    public void helperPredicates() {
        assertTrue(DodoResultPolicy.isSuccessLike(DodoResultPolicy.Outcome.SUCCESS));
        assertFalse(DodoResultPolicy.isSuccessLike(DodoResultPolicy.Outcome.UNKNOWN));

        assertFalse(DodoResultPolicy.shouldBreakItem(DodoResultPolicy.Outcome.RETRYABLE));
        assertTrue(DodoResultPolicy.shouldBreakItem(DodoResultPolicy.Outcome.UNKNOWN));
        assertTrue(DodoResultPolicy.shouldBreakItem(DodoResultPolicy.Outcome.ALREADY_DONE));
        assertFalse(DodoResultPolicy.shouldBreakItem(null));

        assertTrue(DodoResultPolicy.shouldStopRound(DodoResultPolicy.Outcome.RISK_CONTROL));
        assertTrue(DodoResultPolicy.shouldStopRound(DodoResultPolicy.Outcome.SERVER_BUSY));
        assertTrue(DodoResultPolicy.shouldStopRound(DodoResultPolicy.Outcome.QUOTA_FULL));
        assertFalse(DodoResultPolicy.shouldStopRound(DodoResultPolicy.Outcome.RETRYABLE));
        assertFalse(DodoResultPolicy.shouldStopRound(DodoResultPolicy.Outcome.UNKNOWN));
        assertFalse(DodoResultPolicy.shouldStopRound(null));

        assertTrue(DodoResultPolicy.canRetry(DodoResultPolicy.Outcome.RETRYABLE));
        assertFalse(DodoResultPolicy.canRetry(DodoResultPolicy.Outcome.UNKNOWN));
    }

    @Test
    public void retryDelayGrowsAndCaps() {
        assertEquals(0L, DodoResultPolicy.retryDelayMillis(0));
        assertEquals(5_000L, DodoResultPolicy.retryDelayMillis(1));
        assertEquals(10_000L, DodoResultPolicy.retryDelayMillis(2));
        assertEquals(20_000L, DodoResultPolicy.retryDelayMillis(3));
        assertEquals(40_000L, DodoResultPolicy.retryDelayMillis(4));
        assertEquals(60_000L, DodoResultPolicy.retryDelayMillis(5));
        assertEquals(60_000L, DodoResultPolicy.retryDelayMillis(20));
    }
}
