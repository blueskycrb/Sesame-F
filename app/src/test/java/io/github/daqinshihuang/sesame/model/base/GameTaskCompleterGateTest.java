package io.github.daqinshihuang.sesame.model.base;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class GameTaskCompleterGateTest {

    @Test
    public void jsonClassificationDelegatesToSharedPolicy() throws Exception {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                GameTaskCompleterRequestGate.classify(new org.json.JSONObject("{\"success\":true}")));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                GameTaskCompleterRequestGate.classify(new org.json.JSONObject("{\"resultCode\":1009}")));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                GameTaskCompleterRequestGate.classify(
                        new org.json.JSONObject("{\"serverGuardReplay\":true,\"resultCode\":1009}")));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                GameTaskCompleterRequestGate.classify(new org.json.JSONObject("{\"success\":false}")));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                GameTaskCompleterRequestGate.classify(new org.json.JSONObject("{\"ret\":[\"SUCCESS::调用成功\"]}")));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                GameTaskCompleterRequestGate.classify(
                        new org.json.JSONObject("{\"resultCode\":\"1004\",\"desc\":\"参数错误\"}")));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                GameTaskCompleterRequestGate.classify((org.json.JSONObject) null));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(4, GameTaskCompleterRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GAMECOMPLETE_QUERY));
        assertEquals(3, GameTaskCompleterRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GAMECOMPLETE_ACTION));
        assertEquals(3, GameTaskCompleterRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GAMECOMPLETE_THIRD));
        assertEquals(6, GameTaskCompleterRequestGate.maxAttemptsFor("gamecomplete.other"));
    }

    @Test
    public void categoryAndKeyMappingCoverCompleterCalls() {
        assertEquals(MemberActionBudget.CAT_GAMECOMPLETE_QUERY,
                GameTaskCompleterRpcCall.categoryOf(
                        "com.alipay.gamecenteruprod.biz.rpc.queryGameComponent", "[]"));
        assertEquals(MemberActionBudget.CAT_GAMECOMPLETE_ACTION,
                GameTaskCompleterRpcCall.categoryOf(
                        "com.alipay.gamecenteruprod.biz.rpc.v3.submitUserAction", "[]"));
        assertEquals(MemberActionBudget.CAT_GAMECOMPLETE_THIRD,
                GameTaskCompleterRpcCall.categoryOf("mtop.aplatform.taobaolife.get", "{}"));
        assertEquals(MemberActionBudget.CAT_GAMECOMPLETE_ACTION,
                GameTaskCompleterRpcCall.categoryOf("com.alipay.unknown.api", "{}"));
        assertEquals("api|appId=2021005",
                GameTaskCompleterRpcCall.requestKey("api", "[{\"appId\":\"2021005\"}]"));
        assertEquals("api", GameTaskCompleterRpcCall.requestKey("api", ""));
        assertEquals("api", GameTaskCompleterRpcCall.requestKey("api", null));
    }
}
