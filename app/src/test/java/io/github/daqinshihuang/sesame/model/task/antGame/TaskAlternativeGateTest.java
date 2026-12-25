package io.github.daqinshihuang.sesame.model.task.antGame;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class TaskAlternativeGateTest {

    @Test
    public void resultClassificationKeepsTaskAlternativeSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                TaskAlternativeRequestGate.classify("{\"ret\":[\"SUCCESS::接口调用成功\"]}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                TaskAlternativeRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                TaskAlternativeRequestGate.classify("{\"code\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                TaskAlternativeRequestGate.classify("{\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                TaskAlternativeRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                TaskAlternativeRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                TaskAlternativeRequestGate.classify("{\"ret\":[\"FAIL_SYS_SESSION_EXPIRED::会话失效\"]}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                TaskAlternativeRequestGate.classify("{\"ret\":[\"FAIL_SYS_TOKEN_EMPTY::令牌为空\"]}"));
        // 逐任务上限只停该项，不熔断整轮
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                TaskAlternativeRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                TaskAlternativeRequestGate.classify("{\"ret\":[\"FAIL_BIZ_BIZ_ERROR::已领完\"]}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                TaskAlternativeRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                TaskAlternativeRequestGate.classify("{\"memo\":\"系统繁忙\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                TaskAlternativeRequestGate.classify("{\"resultCode\":\"TIMEOUT\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                TaskAlternativeRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                TaskAlternativeRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                TaskAlternativeRequestGate.classify("{\"serverGuardReplay\":true,\"code\":\"1009\",\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                TaskAlternativeRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                TaskAlternativeRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(40, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_COMPONENT));
        assertEquals(40, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_ENTER));
        assertEquals(30, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_PRIZE));
        assertEquals(20, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_BROWSE));
        assertEquals(20, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_FLOATING));
        assertEquals(10, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_AWARD));
        assertEquals(10, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_SCHEMA));
        assertEquals(10, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_TAOBAO));
        assertEquals(10, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_TAOLIFE));
        assertEquals(6, TaskAlternativeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TASKALT_OTHER));
    }

    @Test
    public void categoryMappingCoversAllTaskAlternativeEndpoints() {
        assertEquals(MemberActionBudget.CAT_TASKALT_COMPONENT,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.queryGameComponent",
                        "[{\"appId\":\"a1\"}]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_ENTER,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserAction",
                        "[{\"appId\":\"a1\"}]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_ENTER,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gameevent.biz.rpc.submitEvent",
                        "[{\"appId\":\"a1\"}]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_ENTER,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.submitUserPlayDurationAction",
                        "[{\"appId\":\"a1\"}]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_AWARD,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.drawGameCenterAward",
                        "[{\"sceneId\":\"s1\"}]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_BROWSE,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.queryHomePage", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_BROWSE,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.external.gamecenter.completeBrowseTask", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_BROWSE,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.external.gamecenter.batchReceiveTaskPrize", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_BROWSE,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.external.gamecenter.queryRecommendGames", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_FLOATING,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.channeltask.floatingball.consult", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_FLOATING,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.channeltask.floatingball.complete", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_SCHEMA,
                TaskAlternativeRpcCall.categoryOf("alipay.antmember.callApp.queryCallAppSchema", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_PRIZE,
                TaskAlternativeRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.receiveLadderTaskPrize", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_PRIZE,
                TaskAlternativeRpcCall.categoryOf("com.alipay.antgame.walkgrid.receiveZlTaskPrize", "[]"));
        assertEquals(MemberActionBudget.CAT_TASKALT_TAOBAO,
                TaskAlternativeRpcCall.categoryOf("mtop.tmall.farm.orchard.task.notifyAlipayTaskFinish", "{}"));
        assertEquals(MemberActionBudget.CAT_TASKALT_TAOLIFE,
                TaskAlternativeRpcCall.categoryOf("mtop.aplatform.taobaolife.get",
                        "{\"bizType\":\"achievement.antFinishTask\"}"));
        assertEquals(MemberActionBudget.CAT_TASKALT_OTHER,
                TaskAlternativeRpcCall.categoryOf("some.unknown.rpc", "[]"));
    }

    @Test
    public void requestKeyCarriesKeyParameters() {
        assertEquals("api|appId=a1", TaskAlternativeRpcCall.requestKey("api", "[{\"appId\":\"a1\"}]"));
        assertEquals("api|sceneId=s9", TaskAlternativeRpcCall.requestKey("api", "{\"sceneId\":\"s9\"}"));
        assertEquals("api", TaskAlternativeRpcCall.requestKey("api", "not-json"));
        assertTrue(TaskAlternativeRpcCall.requestKey("api", "[{\"appId\":\"a1\"}]")
                .startsWith("api|"));
    }
}
