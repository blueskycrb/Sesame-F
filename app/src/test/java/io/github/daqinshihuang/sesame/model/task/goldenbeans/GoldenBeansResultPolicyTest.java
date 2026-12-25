package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GoldenBeansResultPolicyTest {

    private static JSONObject jo(String code, String desc) throws Exception {
        JSONObject o = new JSONObject();
        if (code != null) {
            o.put("code", code);
        }
        if (desc != null) {
            o.put("desc", desc);
        }
        return o;
    }

    @Test
    public void nullJsonIsUnknown() {
        assertEquals(GoldenBeansResultPolicy.Outcome.UNKNOWN,
                GoldenBeansResultPolicy.classify(null));
        assertEquals(GoldenBeansResultPolicy.Outcome.UNKNOWN,
                GoldenBeansResultPolicy.classify("", ""));
    }

    @Test
    public void successFlagIsSuccess() throws Exception {
        JSONObject o = new JSONObject();
        o.put("success", true);
        assertEquals(GoldenBeansResultPolicy.Outcome.SUCCESS,
                GoldenBeansResultPolicy.classify(o));
    }

    @Test
    public void resultCode100IsSuccess() throws Exception {
        JSONObject o = new JSONObject();
        o.put("resultCode", "100");
        assertEquals(GoldenBeansResultPolicy.Outcome.SUCCESS,
                GoldenBeansResultPolicy.classify(o));
        JSONObject o2 = new JSONObject();
        o2.put("resultCode", "SUCCESS");
        assertEquals(GoldenBeansResultPolicy.Outcome.SUCCESS,
                GoldenBeansResultPolicy.classify(o2));
    }

    @Test
    public void code100000000IsSuccess() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.SUCCESS,
                GoldenBeansResultPolicy.classify(jo("100000000", "ok")));
    }

    @Test
    public void riskControlCode1009() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.RISK_CONTROL,
                GoldenBeansResultPolicy.classify(jo("1009", "x")));
    }

    @Test
    public void riskControlCode600000027() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.RISK_CONTROL,
                GoldenBeansResultPolicy.classify(jo("600000027", "x")));
    }

    @Test
    public void riskControlByText() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.RISK_CONTROL,
                GoldenBeansResultPolicy.classify(jo("0", "请完成验证后继续操作")));
        assertEquals(GoldenBeansResultPolicy.Outcome.RISK_CONTROL,
                GoldenBeansResultPolicy.classify(jo("0", "操作过于频繁")));
    }

    @Test
    public void serverBusyByCodeAndText() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.SERVER_BUSY,
                GoldenBeansResultPolicy.classify(jo("102", "x")));
        assertEquals(GoldenBeansResultPolicy.Outcome.SERVER_BUSY,
                GoldenBeansResultPolicy.classify(jo("0", "系统繁忙，请稍后再试")));
    }

    @Test
    public void quotaLimitByCodeAndText() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.QUOTA_LIMIT,
                GoldenBeansResultPolicy.classify(jo("QUOTA_FULL", "x")));
        assertEquals(GoldenBeansResultPolicy.Outcome.QUOTA_LIMIT,
                GoldenBeansResultPolicy.classify(jo("0", "今日兑换次数已用完")));
        assertEquals(GoldenBeansResultPolicy.Outcome.QUOTA_LIMIT,
                GoldenBeansResultPolicy.classify(jo("0", "已达今日上限")));
    }

    @Test
    public void alreadyDoneByCodeAndText() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.ALREADY_DONE,
                GoldenBeansResultPolicy.classify(jo("ALREADY_DONE", "x")));
        assertEquals(GoldenBeansResultPolicy.Outcome.ALREADY_DONE,
                GoldenBeansResultPolicy.classify(jo("0", "今日已签到")));
        assertEquals(GoldenBeansResultPolicy.Outcome.ALREADY_DONE,
                GoldenBeansResultPolicy.classify(jo("0", "奖励已领取")));
    }

    @Test
    public void terminalAndUnsupported() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.TERMINAL,
                GoldenBeansResultPolicy.classify(jo("1004", "请求不合法")));
        assertEquals(GoldenBeansResultPolicy.Outcome.UNSUPPORTED,
                GoldenBeansResultPolicy.classify(jo("400000040", "x")));
    }

    @Test
    public void retryableByCodeAndText() throws Exception {
        assertEquals(GoldenBeansResultPolicy.Outcome.RETRYABLE,
                GoldenBeansResultPolicy.classify(jo("3000", "x")));
        assertEquals(GoldenBeansResultPolicy.Outcome.RETRYABLE,
                GoldenBeansResultPolicy.classify(jo("0", "网络超时，请稍后重试")));
    }

    @Test
    public void riskBeatsSuccessFlag() throws Exception {
        JSONObject o = new JSONObject();
        o.put("success", true);
        o.put("code", "1009");
        assertEquals(GoldenBeansResultPolicy.Outcome.RISK_CONTROL,
                GoldenBeansResultPolicy.classify(o));
    }

    @Test
    public void retryableFlagHonouredWhenUnknown() throws Exception {
        JSONObject o = new JSONObject();
        o.put("retryable", true);
        assertEquals(GoldenBeansResultPolicy.Outcome.RETRYABLE,
                GoldenBeansResultPolicy.classify(o));
    }

    @Test
    public void outcomePredicates() {
        assertTrue(GoldenBeansResultPolicy.isSuccessLike(GoldenBeansResultPolicy.Outcome.SUCCESS));
        assertTrue(GoldenBeansResultPolicy.isSuccessLike(GoldenBeansResultPolicy.Outcome.ALREADY_DONE));
        assertFalse(GoldenBeansResultPolicy.isSuccessLike(GoldenBeansResultPolicy.Outcome.RETRYABLE));

        assertTrue(GoldenBeansResultPolicy.shouldStopLoop(GoldenBeansResultPolicy.Outcome.RISK_CONTROL));
        assertTrue(GoldenBeansResultPolicy.shouldStopLoop(GoldenBeansResultPolicy.Outcome.SERVER_BUSY));
        assertTrue(GoldenBeansResultPolicy.shouldStopLoop(GoldenBeansResultPolicy.Outcome.QUOTA_LIMIT));
        assertTrue(GoldenBeansResultPolicy.shouldStopLoop(GoldenBeansResultPolicy.Outcome.TERMINAL));
        assertFalse(GoldenBeansResultPolicy.shouldStopLoop(GoldenBeansResultPolicy.Outcome.RETRYABLE));

        assertTrue(GoldenBeansResultPolicy.shouldStopDay(GoldenBeansResultPolicy.Outcome.QUOTA_LIMIT));
        assertFalse(GoldenBeansResultPolicy.shouldStopDay(GoldenBeansResultPolicy.Outcome.SERVER_BUSY));
        assertFalse(GoldenBeansResultPolicy.shouldStopDay(GoldenBeansResultPolicy.Outcome.RISK_CONTROL));

        assertTrue(GoldenBeansResultPolicy.canRetry(GoldenBeansResultPolicy.Outcome.RETRYABLE));
        assertFalse(GoldenBeansResultPolicy.canRetry(GoldenBeansResultPolicy.Outcome.TERMINAL));
    }

    @Test
    public void retryDelayIsExponentialAndCapped() {
        assertEquals(2_000L, GoldenBeansResultPolicy.retryDelayMs(1));
        assertEquals(4_000L, GoldenBeansResultPolicy.retryDelayMs(2));
        assertEquals(8_000L, GoldenBeansResultPolicy.retryDelayMs(3));
        assertEquals(GoldenBeansResultPolicy.MAX_RETRY_DELAY_MS,
                GoldenBeansResultPolicy.retryDelayMs(10));
        assertEquals(2_000L, GoldenBeansResultPolicy.retryDelayMs(0));
    }

    @Test
    public void fieldExtractionFallsBackAcrossFields() throws Exception {
        JSONObject o = new JSONObject();
        o.put("resultCode", "1009");
        o.put("resultDesc", "验证后继续");
        assertEquals("1009", GoldenBeansResultPolicy.codeOf(o));
        assertEquals("验证后继续", GoldenBeansResultPolicy.descOf(o));

        JSONObject o2 = new JSONObject();
        o2.put("errorCode", "102");
        o2.put("errorMessage", "系统繁忙");
        assertEquals("102", GoldenBeansResultPolicy.codeOf(o2));
        assertEquals("系统繁忙", GoldenBeansResultPolicy.descOf(o2));
        assertEquals("", GoldenBeansResultPolicy.descOf(null));
    }

    @Test
    public void isOkLikeMatchesSupportContract() throws Exception {
        JSONObject o = new JSONObject();
        o.put("success", true);
        assertTrue(GoldenBeansResultPolicy.isOkLike(o));
        assertTrue(GoldenBeansResultPolicy.isOkLike(jo("100000000", "")));
        assertFalse(GoldenBeansResultPolicy.isOkLike(jo("102", "")));
        assertFalse(GoldenBeansResultPolicy.isOkLike(null));
    }
}
