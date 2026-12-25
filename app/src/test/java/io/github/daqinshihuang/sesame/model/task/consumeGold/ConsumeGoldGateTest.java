package io.github.daqinshihuang.sesame.model.task.consumeGold;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class ConsumeGoldGateTest {

    @Test
    public void resultClassificationKeepsConsumeGoldSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ConsumeGoldRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"200\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ConsumeGoldRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ConsumeGoldRequestGate.classify("{\"memo\":\"已领取\"}"));
        // 单任务上限只停当前项，不熔断整轮：配额降级为已完成
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ConsumeGoldRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"600000027\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                ConsumeGoldRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                ConsumeGoldRequestGate.classify("{\"resultCode\":\"TIMEOUT\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                ConsumeGoldRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ConsumeGoldRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ConsumeGoldRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ConsumeGoldRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":\"1009\",\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                ConsumeGoldRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ConsumeGoldRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(30, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_PROMO));
        assertEquals(12, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_TASK));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_INDEX));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_SIGNUP));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_SEND));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_RECEIVE));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_SIGN));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_BOX));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_ADS));
        assertEquals(6, ConsumeGoldRequestGate.maxAttemptsFor(MemberActionBudget.CAT_CG_OTHER));
    }

    @Test
    public void categoryMappingCoversAllConsumeGoldFamilies() {
        assertEquals(MemberActionBudget.CAT_CG_TASK,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.taskV2.index",
                        "[{\"taskSceneCode\":\"CG_TASK_LIST\"}]"));
        assertEquals(MemberActionBudget.CAT_CG_INDEX,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.index", ""));
        assertEquals(MemberActionBudget.CAT_CG_SIGN,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.task.signin.calendar", "[{}]"));
        assertEquals(MemberActionBudget.CAT_CG_BOX,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.task.openBoxAward",
                        "[{\"bizType\":\"CONSUME_GOLD\"}]"));
        assertEquals(MemberActionBudget.CAT_CG_SIGNUP,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.taskV2.trigger",
                        "[{\"taskId\":\"t1\",\"triggerAction\":\"SIGN_UP\"}]"));
        assertEquals(MemberActionBudget.CAT_CG_SEND,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.taskV2.trigger",
                        "[{\"taskId\":\"t1\",\"triggerAction\":\"SEND\"}]"));
        assertEquals(MemberActionBudget.CAT_CG_RECEIVE,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.taskV2.trigger",
                        "[{\"taskId\":\"t1\",\"triggerAction\":\"RECEIVE\"}]"));
        assertEquals(MemberActionBudget.CAT_CG_OTHER,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.taskV2.trigger",
                        "[{\"taskId\":\"t1\",\"triggerAction\":\"UNKNOWN\"}]"));
        assertEquals(MemberActionBudget.CAT_CG_PROMO,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.index.promo.trigger", ""));
        assertEquals(MemberActionBudget.CAT_CG_ADS,
                ConsumeGoldRpcCall.categoryOf("alipay.mobile.ipsponsorprod.consume.gold.send.promo.advertisement",
                        "[{\"outBizNo\":\"o1\"}]"));
        assertEquals(MemberActionBudget.CAT_CG_OTHER,
                ConsumeGoldRpcCall.categoryOf("com.alipay.unknown.api", ""));
        assertEquals(MemberActionBudget.CAT_CG_OTHER, ConsumeGoldRpcCall.categoryOf(null, null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", ConsumeGoldRpcCall.requestKey("api", ""));
        assertEquals("api", ConsumeGoldRpcCall.requestKey("api", null));
        assertEquals("api", ConsumeGoldRpcCall.requestKey(" api ", ""));
        assertEquals("api|taskSceneCode=CG_TASK_LIST",
                ConsumeGoldRpcCall.requestKey("api", "{\"taskSceneCode\":\"CG_TASK_LIST\"}"));
        assertEquals("api|taskId=t1",
                ConsumeGoldRpcCall.requestKey("api", "{\"taskId\":\"t1\",\"triggerAction\":\"RECEIVE\"}"));
        assertEquals("api|outBizNo=o1",
                ConsumeGoldRpcCall.requestKey("api", "{\"outBizNo\":\"o1\"}"));
        assertEquals("api|taskId=t2",
                ConsumeGoldRpcCall.requestKey("api", "{\"taskSceneCode\":\"\",\"taskId\":\"t2\"}"));
    }
}
