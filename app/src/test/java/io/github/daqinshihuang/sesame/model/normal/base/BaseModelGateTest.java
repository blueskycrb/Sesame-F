package io.github.daqinshihuang.sesame.model.normal.base;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class BaseModelGateTest {

    @Test
    public void jsonClassificationDelegatesToSharedPolicy() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                BaseModelRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                BaseModelRequestGate.classify("{\"resultCode\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                BaseModelRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BaseModelRequestGate.classify("{\"resultDesc\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                BaseModelRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":1009}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                BaseModelRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                BaseModelRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                BaseModelRequestGate.classify("{\"code\":102}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                BaseModelRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                BaseModelRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                BaseModelRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                BaseModelRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(3, BaseModelRequestGate.maxAttemptsFor(MemberActionBudget.CAT_BASE_RPC));
        assertEquals(3, BaseModelRequestGate.maxAttemptsFor("base.other"));
    }

    @Test
    public void categoryAndKeyMappingCoverCustomRpc() {
        assertEquals(MemberActionBudget.CAT_BASE_RPC,
                BaseModelRpcCall.categoryOf("alipay.antforest.forest.h5.queryMiscInfo", "[]"));
        assertEquals("alipay.antforest.forest.h5.queryMiscInfo|[{\"a\":1}]",
                BaseModelRpcCall.requestKey("alipay.antforest.forest.h5.queryMiscInfo", "[{\"a\":1}]"));
        assertEquals("api", BaseModelRpcCall.requestKey("api", ""));
        assertEquals("api", BaseModelRpcCall.requestKey("api", null));
    }
}
