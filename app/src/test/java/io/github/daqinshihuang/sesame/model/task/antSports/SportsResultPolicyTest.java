package io.github.daqinshihuang.sesame.model.task.antSports;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SportsResultPolicyTest {

    @Test
    public void successBooleanAndCodes() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("success", true);
        assertEquals(SportsResultPolicy.Outcome.SUCCESS, SportsResultPolicy.classify(jo));
        assertEquals(SportsResultPolicy.Outcome.SUCCESS, SportsResultPolicy.classify("100", ""));
        assertEquals(SportsResultPolicy.Outcome.SUCCESS, SportsResultPolicy.classify("100000000", ""));
        assertTrue(SportsResultPolicy.isOkLike(jo));
    }

    @Test
    public void nullJsonIsUnknown() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.UNKNOWN, SportsResultPolicy.classify((JSONObject) null));
        assertFalse(SportsResultPolicy.isOkLike(null));
    }

    @Test
    public void risk1009InErrorAndErrorTip() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.RISK_CONTROL, SportsResultPolicy.classify("1009", ""));
        JSONObject jo = new JSONObject();
        jo.put("errorTip", "1009");
        assertEquals(SportsResultPolicy.Outcome.RISK_CONTROL, SportsResultPolicy.classify(jo));
        JSONObject jo2 = new JSONObject();
        jo2.put("error", 1009);
        assertEquals(SportsResultPolicy.Outcome.RISK_CONTROL, SportsResultPolicy.classify(jo2));
    }

    @Test
    public void riskKeywordsAnd600000027() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.RISK_CONTROL,
                SportsResultPolicy.classify("600000027", ""));
        assertEquals(SportsResultPolicy.Outcome.RISK_CONTROL,
                SportsResultPolicy.classify("", "请完成安全验证后继续"));
        assertEquals(SportsResultPolicy.Outcome.RISK_CONTROL,
                SportsResultPolicy.classify("", "当前人气太旺，请稍后再试"));
        assertEquals(SportsResultPolicy.Outcome.RISK_CONTROL,
                SportsResultPolicy.classify("", "操作频繁"));
    }

    @Test
    public void busyIsSeparateFromRisk() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.SERVER_BUSY, SportsResultPolicy.classify("102", ""));
        assertEquals(SportsResultPolicy.Outcome.SERVER_BUSY,
                SportsResultPolicy.classify("", "服务器正在开小差，请稍后再试"));
        assertFalse(SportsResultPolicy.shouldStopDay(SportsResultPolicy.Outcome.SERVER_BUSY));
    }

    @Test
    public void quotaLimitVariants() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.QUOTA_LIMIT,
                SportsResultPolicy.classify("", "今日次数已用完"));
        assertEquals(SportsResultPolicy.Outcome.QUOTA_LIMIT,
                SportsResultPolicy.classify("", "已达上限"));
        assertEquals(SportsResultPolicy.Outcome.QUOTA_LIMIT,
                SportsResultPolicy.classify("", "健康能量不足"));
        assertEquals(SportsResultPolicy.Outcome.QUOTA_LIMIT,
                SportsResultPolicy.classify("INSUFFICIENT_ENERGY", ""));
        assertTrue(SportsResultPolicy.shouldStopDay(SportsResultPolicy.Outcome.QUOTA_LIMIT));
    }

    @Test
    public void alreadyDoneVariants() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.ALREADY_DONE,
                SportsResultPolicy.classify("", "今日已签到"));
        assertEquals(SportsResultPolicy.Outcome.ALREADY_DONE,
                SportsResultPolicy.classify("", "奖励已领取"));
        assertEquals(SportsResultPolicy.Outcome.ALREADY_DONE,
                SportsResultPolicy.classify("", "无法重复领取"));
        assertTrue(SportsResultPolicy.isSuccessLike(SportsResultPolicy.Outcome.ALREADY_DONE));
    }

    @Test
    public void unsupportedRpc() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.UNSUPPORTED,
                SportsResultPolicy.classify("400000040", ""));
        assertFalse(SportsResultPolicy.isSuccessLike(SportsResultPolicy.Outcome.UNSUPPORTED));
        assertTrue(SportsResultPolicy.shouldStopLoop(SportsResultPolicy.Outcome.UNSUPPORTED));
    }

    @Test
    public void terminalVsRetryable() throws Exception {
        assertEquals(SportsResultPolicy.Outcome.TERMINAL, SportsResultPolicy.classify("1004", ""));
        assertEquals(SportsResultPolicy.Outcome.TERMINAL,
                SportsResultPolicy.classify("REQ_PARAM_ILLEGAL", ""));
        assertEquals(SportsResultPolicy.Outcome.TERMINAL,
                SportsResultPolicy.classify("PATH_OFFLINE", ""));
        assertEquals(SportsResultPolicy.Outcome.RETRYABLE,
                SportsResultPolicy.classify("3000", "系统出错，正在排查"));
        assertEquals(SportsResultPolicy.Outcome.RETRYABLE,
                SportsResultPolicy.classify("", "网络超时"));
        assertTrue(SportsResultPolicy.canRetry(SportsResultPolicy.Outcome.RETRYABLE));
        assertFalse(SportsResultPolicy.shouldStopDay(SportsResultPolicy.Outcome.RETRYABLE));
    }

    @Test
    public void businessOutcomeBeatsSuccessBoolean() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("success", true);
        jo.put("code", "102");
        assertEquals(SportsResultPolicy.Outcome.SERVER_BUSY, SportsResultPolicy.classify(jo));
    }

    @Test
    public void stopLoopCoversAllFatalOutcomes() throws Exception {
        assertTrue(SportsResultPolicy.shouldStopLoop(SportsResultPolicy.Outcome.QUOTA_LIMIT));
        assertTrue(SportsResultPolicy.shouldStopLoop(SportsResultPolicy.Outcome.RISK_CONTROL));
        assertTrue(SportsResultPolicy.shouldStopLoop(SportsResultPolicy.Outcome.SERVER_BUSY));
        assertTrue(SportsResultPolicy.shouldStopLoop(SportsResultPolicy.Outcome.TERMINAL));
        assertFalse(SportsResultPolicy.shouldStopLoop(SportsResultPolicy.Outcome.SUCCESS));
        assertFalse(SportsResultPolicy.shouldStopLoop(SportsResultPolicy.Outcome.RETRYABLE));
    }

    @Test
    public void sportsRiskStopsWholeDay() throws Exception {
        assertTrue(SportsResultPolicy.shouldStopDay(SportsResultPolicy.Outcome.RISK_CONTROL));
        assertFalse(SportsResultPolicy.shouldStopDay(SportsResultPolicy.Outcome.UNKNOWN));
    }

    @Test
    public void retryDelayIsExponentialAndCapped() throws Exception {
        assertEquals(2_000L, SportsResultPolicy.retryDelayMs(1));
        assertEquals(4_000L, SportsResultPolicy.retryDelayMs(2));
        assertEquals(8_000L, SportsResultPolicy.retryDelayMs(3));
        assertEquals(30_000L, SportsResultPolicy.retryDelayMs(10));
        assertEquals(2_000L, SportsResultPolicy.retryDelayMs(0));
    }

    @Test
    public void codeAndDescExtraction() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("errorMessage", "服务繁忙");
        assertEquals("服务繁忙", SportsResultPolicy.descOf(jo));
        jo.put("code", "102");
        assertEquals("102", SportsResultPolicy.codeOf(jo));
        assertEquals("", SportsResultPolicy.codeOf(null));
        assertEquals("", SportsResultPolicy.descOf(null));
    }

    @Test
    public void retryableFlagDrivesOutcome() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("success", false);
        jo.put("retryable", true);
        assertEquals(SportsResultPolicy.Outcome.RETRYABLE, SportsResultPolicy.classify(jo));
    }
}
