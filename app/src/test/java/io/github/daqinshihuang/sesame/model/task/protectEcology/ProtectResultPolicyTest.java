package io.github.daqinshihuang.sesame.model.task.protectEcology;

import org.json.JSONObject;
import org.junit.Test;

import static io.github.daqinshihuang.sesame.model.task.protectEcology.ProtectResultPolicy.Outcome;
import static org.junit.Assert.*;

public class ProtectResultPolicyTest {

    @Test
    public void successCodes() {
        assertEquals(Outcome.SUCCESS, ProtectResultPolicy.classify("SUCCESS", ""));
        assertEquals(Outcome.SUCCESS, ProtectResultPolicy.classify("200", ""));
        assertEquals(Outcome.SUCCESS, ProtectResultPolicy.classify(" success ", ""));
    }

    @Test
    public void alreadyDoneIsSuccessLike() {
        assertEquals(Outcome.ALREADY_DONE, ProtectResultPolicy.classify("", "该保护地已保护"));
        assertEquals(Outcome.ALREADY_DONE, ProtectResultPolicy.classify("", "无法重复领取"));
        assertEquals(Outcome.ALREADY_DONE, ProtectResultPolicy.classify("", "已点亮"));
        assertEquals(Outcome.ALREADY_DONE, ProtectResultPolicy.classify("ALREADY_DONE", ""));
        assertTrue(ProtectResultPolicy.isSuccessLike(Outcome.ALREADY_DONE));
        assertTrue(ProtectResultPolicy.isSuccessLike(Outcome.SUCCESS));
        assertFalse(ProtectResultPolicy.isSuccessLike(Outcome.RETRYABLE));
    }

    @Test
    public void riskControlTakesPriority() {
        assertEquals(Outcome.RISK_CONTROL, ProtectResultPolicy.classify("1009", ""));
        assertEquals(Outcome.RISK_CONTROL, ProtectResultPolicy.classify("40004", "请验证后继续"));
        assertEquals(Outcome.RISK_CONTROL, ProtectResultPolicy.classify("", "人气太旺，请稍后再试"));
        assertEquals(Outcome.RISK_CONTROL, ProtectResultPolicy.classify("1009", "已达上限"));
    }

    @Test
    public void serverBusyCodes() {
        assertEquals(Outcome.SERVER_BUSY, ProtectResultPolicy.classify("102", ""));
        assertEquals(Outcome.SERVER_BUSY, ProtectResultPolicy.classify("", "服务器正在开小差"));
        assertEquals(Outcome.SERVER_BUSY, ProtectResultPolicy.classify("", "系统繁忙"));
    }

    @Test
    public void quotaAndEnergy() {
        assertEquals(Outcome.QUOTA_FULL, ProtectResultPolicy.classify("", "今日已达上限"));
        assertEquals(Outcome.QUOTA_FULL, ProtectResultPolicy.classify("", "次数已满"));
        assertEquals(Outcome.ENERGY_LACK, ProtectResultPolicy.classify("", "能量不足"));
        assertEquals(Outcome.ENERGY_LACK, ProtectResultPolicy.classify("ENERGY_LACK", ""));
    }

    @Test
    public void retryableCodesAndTexts() {
        assertEquals(Outcome.RETRYABLE, ProtectResultPolicy.classify("BUSINESS_CONCURRENCE_INTERCEPT", ""));
        assertEquals(Outcome.RETRYABLE, ProtectResultPolicy.classify("BUSSINESS_CONCURRENCE_INTERCEPT", ""));
        assertEquals(Outcome.RETRYABLE, ProtectResultPolicy.classify("TIMEOUT", ""));
        assertEquals(Outcome.RETRYABLE, ProtectResultPolicy.classify("", "网络异常"));
        assertEquals(Outcome.RETRYABLE, ProtectResultPolicy.classify("", "Request Timeout"));
        assertEquals(Outcome.RETRYABLE, ProtectResultPolicy.classify("", "操作并发冲突"));
        assertTrue(ProtectResultPolicy.canRetry(Outcome.RETRYABLE));
        assertFalse(ProtectResultPolicy.canRetry(Outcome.UNKNOWN));
    }

    @Test
    public void unknownAndNull() {
        assertEquals(Outcome.UNKNOWN, ProtectResultPolicy.classify("999", "未知错误"));
        assertEquals(Outcome.UNKNOWN, ProtectResultPolicy.classify(null, null));
        assertEquals(Outcome.UNKNOWN, ProtectResultPolicy.classify((String) null, ""));
    }

    @Test
    public void classifyFromJsonFields() throws Exception {
        JSONObject ok = new JSONObject();
        ok.put("resultCode", "SUCCESS");
        assertEquals(Outcome.SUCCESS, ProtectResultPolicy.classify(ok));

        JSONObject busy = new JSONObject();
        busy.put("resultCode", "102");
        assertEquals(Outcome.SERVER_BUSY, ProtectResultPolicy.classify(busy));

        JSONObject retry = new JSONObject();
        retry.put("memo", "网络超时");
        assertEquals(Outcome.RETRYABLE, ProtectResultPolicy.classify(retry));

        assertEquals(Outcome.UNKNOWN, ProtectResultPolicy.classify((JSONObject) null));
    }

    @Test
    public void breakAndStopDecisions() {
        assertFalse(ProtectResultPolicy.shouldBreakItem(Outcome.RETRYABLE));
        assertTrue(ProtectResultPolicy.shouldBreakItem(Outcome.SUCCESS));
        assertTrue(ProtectResultPolicy.shouldBreakItem(Outcome.UNKNOWN));
        assertTrue(ProtectResultPolicy.shouldBreakItem(Outcome.QUOTA_FULL));
        assertFalse(ProtectResultPolicy.shouldBreakItem(null));

        assertTrue(ProtectResultPolicy.shouldStopRound(Outcome.RISK_CONTROL));
        assertTrue(ProtectResultPolicy.shouldStopRound(Outcome.SERVER_BUSY));
        assertFalse(ProtectResultPolicy.shouldStopRound(Outcome.UNKNOWN));
        assertFalse(ProtectResultPolicy.shouldStopRound(Outcome.RETRYABLE));
        assertFalse(ProtectResultPolicy.shouldStopRound(null));
    }

    @Test
    public void retryDelayBacksOffAndCaps() {
        assertEquals(0L, ProtectResultPolicy.retryDelayMillis(0));
        assertEquals(5_000L, ProtectResultPolicy.retryDelayMillis(1));
        assertEquals(10_000L, ProtectResultPolicy.retryDelayMillis(2));
        assertEquals(20_000L, ProtectResultPolicy.retryDelayMillis(3));
        assertEquals(40_000L, ProtectResultPolicy.retryDelayMillis(4));
        assertEquals(60_000L, ProtectResultPolicy.retryDelayMillis(5));
        assertEquals(60_000L, ProtectResultPolicy.retryDelayMillis(99));
    }
}
