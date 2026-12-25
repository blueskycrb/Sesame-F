package io.github.daqinshihuang.sesame.model.task.greenFinance;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class GreenFinanceResultPolicyTest {

    @Test
    public void nullObjectIsUnknown() throws Exception {
        assertEquals(GreenFinanceResultPolicy.Outcome.UNKNOWN,
                GreenFinanceResultPolicy.classify((JSONObject) null));
    }

    @Test
    public void successBooleanIsSuccess() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("success", true);
        jo.put("resultDesc", "处理成功");
        assertEquals(GreenFinanceResultPolicy.Outcome.SUCCESS,
                GreenFinanceResultPolicy.classify(jo));
    }

    @Test
    public void successCodeIsSuccess() throws Exception {
        assertEquals(GreenFinanceResultPolicy.Outcome.SUCCESS,
                GreenFinanceResultPolicy.classify("100", ""));
        assertEquals(GreenFinanceResultPolicy.Outcome.SUCCESS,
                GreenFinanceResultPolicy.classify("SUCCESS", ""));
        assertEquals(GreenFinanceResultPolicy.Outcome.SUCCESS,
                GreenFinanceResultPolicy.classify("100000000", ""));
    }

    @Test
    public void riskControlCodesAndTextsWinOverOtherSignals() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("success", false);
        jo.put("error", "1009");
        jo.put("errorTip", "请完成验证后继续");
        assertEquals(GreenFinanceResultPolicy.Outcome.RISK_CONTROL,
                GreenFinanceResultPolicy.classify(jo));
        assertTrue(GreenFinanceResultPolicy.isRisk(jo));

        for (String text : new String[]{"人气太旺", "操作频繁", "安全验证", "账号异常", "风险操作"}) {
            assertEquals(text, GreenFinanceResultPolicy.Outcome.RISK_CONTROL,
                    GreenFinanceResultPolicy.classify("", text));
        }
    }

    @Test
    public void quotaLimitCodesAreDetected() throws Exception {
        for (String code : new String[]{"600000027", "600000028", "600000029", "600000031",
                "QUOTA_FULL", "LIMIT_EXCEEDED", "NO_QUOTA", "B_OVER_LIMIT_COUNT"}) {
            assertEquals(code, GreenFinanceResultPolicy.Outcome.QUOTA_LIMIT,
                    GreenFinanceResultPolicy.classify(code, ""));
        }
    }

    @Test
    public void quotaLimitTextsAreDetected() throws Exception {
        for (String text : new String[]{"今日次数已满", "已达上限", "今日已达上限", "已领完",
                "库存不足", "今日已领", "已捐完", "金币不足"}) {
            assertEquals(text, GreenFinanceResultPolicy.Outcome.QUOTA_LIMIT,
                    GreenFinanceResultPolicy.classify("", text));
        }
    }

    @Test
    public void serverBusyIsSeparatedFromRetryable() throws Exception {
        for (String code : new String[]{"102", "BUSY", "SYSTEM_BUSY"}) {
            assertEquals(code, GreenFinanceResultPolicy.Outcome.SERVER_BUSY,
                    GreenFinanceResultPolicy.classify(code, ""));
        }
        assertEquals(GreenFinanceResultPolicy.Outcome.SERVER_BUSY,
                GreenFinanceResultPolicy.classify("", "系统繁忙，请稍后再试"));
        assertEquals(GreenFinanceResultPolicy.Outcome.SERVER_BUSY,
                GreenFinanceResultPolicy.classify("", "服务器正在开小差"));
    }

    @Test
    public void alreadyDoneCasesAreIdempotent() throws Exception {
        assertEquals(GreenFinanceResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceResultPolicy.classify("", "今日已打卡"));
        assertEquals(GreenFinanceResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceResultPolicy.classify("", "今天已签到"));
        assertEquals(GreenFinanceResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceResultPolicy.classify("", "已领取奖励"));
        assertEquals(GreenFinanceResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceResultPolicy.classify("HAS_RECEIVED", ""));
        JSONObject jo = new JSONObject();
        jo.put("success", false);
        jo.put("resultDesc", "该场景今日已签到");
        assertTrue(GreenFinanceResultPolicy.isAlreadyDone(jo));
    }

    @Test
    public void ruleCheckFailureIsTerminal() throws Exception {
        assertEquals(GreenFinanceResultPolicy.Outcome.TERMINAL,
                GreenFinanceResultPolicy.classify("", "[20000701]规则检查失败"));
        JSONObject jo = new JSONObject();
        jo.put("success", false);
        jo.put("resultDesc", "[20000701]规则检查失败");
        assertTrue(GreenFinanceResultPolicy.isRuleCheckFailed(jo));
    }

    @Test
    public void terminalCodesAndTexts() throws Exception {
        for (String code : new String[]{"1004", "INVALID_PARAM", "PARAM_ERROR", "UNREGISTER",
                "UNREGISTERED", "CLOSED", "OFFLINE"}) {
            assertEquals(code, GreenFinanceResultPolicy.Outcome.TERMINAL,
                    GreenFinanceResultPolicy.classify(code, ""));
        }
        assertEquals(GreenFinanceResultPolicy.Outcome.TERMINAL,
                GreenFinanceResultPolicy.classify("", "绿色经营未开通"));
        assertEquals(GreenFinanceResultPolicy.Outcome.TERMINAL,
                GreenFinanceResultPolicy.classify("", "活动已结束"));
    }

    @Test
    public void unsupportedRpc() throws Exception {
        assertEquals(GreenFinanceResultPolicy.Outcome.UNSUPPORTED,
                GreenFinanceResultPolicy.classify("400000040", ""));
        assertEquals(GreenFinanceResultPolicy.Outcome.UNSUPPORTED,
                GreenFinanceResultPolicy.classify("", "接口不支持rpc"));
    }

    @Test
    public void retryableErrors() throws Exception {
        for (String code : new String[]{"3000", "REMOTE_INVOKE_EXCEPTION", "TIMEOUT",
                "SYSTEM_ERROR", "NETWORK_ERROR", "503"}) {
            assertEquals(code, GreenFinanceResultPolicy.Outcome.RETRYABLE,
                    GreenFinanceResultPolicy.classify(code, ""));
        }
        assertEquals(GreenFinanceResultPolicy.Outcome.RETRYABLE,
                GreenFinanceResultPolicy.classify("", "网络超时"));
    }

    @Test
    public void unknownFallbackAndRetryableFlag() throws Exception {
        assertEquals(GreenFinanceResultPolicy.Outcome.UNKNOWN,
                GreenFinanceResultPolicy.classify("999", "奇怪的问题"));
        JSONObject jo = new JSONObject();
        jo.put("success", false);
        jo.put("retryable", true);
        assertEquals(GreenFinanceResultPolicy.Outcome.RETRYABLE,
                GreenFinanceResultPolicy.classify(jo));
    }

    @Test
    public void nestedResultFalseIsNotSuccess() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("success", true);
        jo.put("result", false);
        assertTrue(GreenFinanceResultPolicy.isNestedFalse(jo));
        assertEquals(GreenFinanceResultPolicy.Outcome.UNKNOWN,
                GreenFinanceResultPolicy.classify(jo));

        JSONObject ok = new JSONObject();
        ok.put("success", true);
        ok.put("result", true);
        assertFalse(GreenFinanceResultPolicy.isNestedFalse(ok));
        assertEquals(GreenFinanceResultPolicy.Outcome.SUCCESS,
                GreenFinanceResultPolicy.classify(ok));
    }

    @Test
    public void shouldStopLoopAndDayRules() throws Exception {
        assertTrue(GreenFinanceResultPolicy.shouldStopDay(
                GreenFinanceResultPolicy.Outcome.QUOTA_LIMIT));
        assertTrue(GreenFinanceResultPolicy.shouldStopDay(
                GreenFinanceResultPolicy.Outcome.RISK_CONTROL));
        assertFalse(GreenFinanceResultPolicy.shouldStopDay(
                GreenFinanceResultPolicy.Outcome.SERVER_BUSY));
        assertFalse(GreenFinanceResultPolicy.shouldStopDay(
                GreenFinanceResultPolicy.Outcome.RETRYABLE));
        assertTrue(GreenFinanceResultPolicy.shouldStopLoop(
                GreenFinanceResultPolicy.Outcome.SERVER_BUSY));
        assertTrue(GreenFinanceResultPolicy.shouldStopLoop(
                GreenFinanceResultPolicy.Outcome.TERMINAL));
        assertTrue(GreenFinanceResultPolicy.shouldStopLoop(
                GreenFinanceResultPolicy.Outcome.UNSUPPORTED));
        assertFalse(GreenFinanceResultPolicy.shouldStopLoop(
                GreenFinanceResultPolicy.Outcome.RETRYABLE));
        assertFalse(GreenFinanceResultPolicy.shouldStopLoop(
                GreenFinanceResultPolicy.Outcome.ALREADY_DONE));
    }

    @Test
    public void successLikeCoversSuccessAndAlreadyDone() throws Exception {
        assertTrue(GreenFinanceResultPolicy.isSuccessLike(
                GreenFinanceResultPolicy.Outcome.SUCCESS));
        assertTrue(GreenFinanceResultPolicy.isSuccessLike(
                GreenFinanceResultPolicy.Outcome.ALREADY_DONE));
        assertFalse(GreenFinanceResultPolicy.isSuccessLike(
                GreenFinanceResultPolicy.Outcome.UNKNOWN));
        assertTrue(GreenFinanceResultPolicy.canRetry(GreenFinanceResultPolicy.Outcome.RETRYABLE));
        assertFalse(GreenFinanceResultPolicy.canRetry(GreenFinanceResultPolicy.Outcome.QUOTA_LIMIT));
    }

    @Test
    public void retryDelayGrowsExponentiallyAndCaps() throws Exception {
        assertEquals(2000L, GreenFinanceResultPolicy.retryDelayMs(1));
        assertEquals(4000L, GreenFinanceResultPolicy.retryDelayMs(2));
        assertEquals(8000L, GreenFinanceResultPolicy.retryDelayMs(3));
        assertEquals(16000L, GreenFinanceResultPolicy.retryDelayMs(4));
        assertEquals(30000L, GreenFinanceResultPolicy.retryDelayMs(5));
        assertEquals(30000L, GreenFinanceResultPolicy.retryDelayMs(100));
    }

    @Test
    public void codeAndDescExtractionPriority() throws Exception {
        JSONObject jo = new JSONObject();
        jo.put("error", "1009");
        jo.put("errorTip", "验证后继续");
        assertEquals("1009", GreenFinanceResultPolicy.codeOf(jo));
        assertEquals("验证后继续", GreenFinanceResultPolicy.descOf(jo));
        assertEquals("", GreenFinanceResultPolicy.codeOf(null));
        assertEquals("", GreenFinanceResultPolicy.descOf(null));
    }
}
