package io.github.daqinshihuang.sesame.model.task.omegakoiTown;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class OmegakoiTownGateTest {

    @Test
    public void resultClassificationKeepsTownSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"200\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OmegakoiTownRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OmegakoiTownRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OmegakoiTownRequestGate.classify("{\"memo\":\"已领取\"}"));
        // 单房屋/单任务上限只停当前项，不熔断整轮：配额降级为已完成
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OmegakoiTownRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"600000027\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                OmegakoiTownRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OmegakoiTownRequestGate.classify("{\"resultCode\":\"TIMEOUT\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OmegakoiTownRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OmegakoiTownRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OmegakoiTownRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OmegakoiTownRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":\"1009\",\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OmegakoiTownRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OmegakoiTownRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(30, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_COLLECT));
        assertEquals(30, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_HOME));
        assertEquals(20, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_TASK));
        assertEquals(12, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_BUILD));
        assertEquals(12, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_QUEST));
        assertEquals(12, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_USER));
        assertEquals(6, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_SIGN));
        assertEquals(6, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_CROWD));
        assertEquals(6, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_CONFIG));
        assertEquals(6, OmegakoiTownRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TOWN_OTHER));
    }

    @Test
    public void categoryMappingCoversAllTownFamilies() {
        assertEquals(MemberActionBudget.CAT_TOWN_TASK,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.task.getUserTasks", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_TASK,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.task.triggerTaskReward",
                        "[{\"taskId\":\"t1\"}]"));
        assertEquals(MemberActionBudget.CAT_TOWN_SIGN,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.signIn.getSignInStatus", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_SIGN,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.signIn.signIn", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_COLLECT,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.house.collect",
                        "[{\"houseId\":\"h1\",\"id\":1}]"));
        assertEquals(MemberActionBudget.CAT_TOWN_COLLECT,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.balloon.getBalloonsReadyToCollect", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_COLLECT,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.balloon.getCurrentBalloonsByTarget", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_BUILD,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.house.build",
                        "[{\"groundId\":\"g1\",\"houseId\":\"h1\"}]"));
        assertEquals(MemberActionBudget.CAT_TOWN_BUILD,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.ground.buy",
                        "[{\"groundId\":\"g1\"}]"));
        assertEquals(MemberActionBudget.CAT_TOWN_QUEST,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.scenario.getUserQuests", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_QUEST,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.scenario.completeQuest",
                        "[{\"questId\":\"q1\",\"scenarioId\":\"s1\"}]"));
        assertEquals(MemberActionBudget.CAT_TOWN_USER,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.user.getUserScore", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_USER,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.user.getShareId", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_USER,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.user.getFengdieData", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_CROWD,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.common.user.matchCrowd", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_CONFIG,
                OmegakoiTownRpcCall.categoryOf("alipay.mappconfig.queryAppInfo", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_HOME,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.house.product", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_HOME,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.house.getUserHouses", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_HOME,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.ground.getUserGrounds", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_HOME,
                OmegakoiTownRpcCall.categoryOf("com.alipay.omegakoi.town.v2.shop.getProduct", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_OTHER,
                OmegakoiTownRpcCall.categoryOf("com.alipay.unknown.api", ""));
        assertEquals(MemberActionBudget.CAT_TOWN_OTHER, OmegakoiTownRpcCall.categoryOf(null, null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", OmegakoiTownRpcCall.requestKey("api", ""));
        assertEquals("api", OmegakoiTownRpcCall.requestKey("api", null));
        assertEquals("api", OmegakoiTownRpcCall.requestKey(" api ", ""));
        assertEquals("api|houseId=h1", OmegakoiTownRpcCall.requestKey("api", "{\"houseId\":\"h1\",\"id\":3}"));
        assertEquals("api|taskId=t1", OmegakoiTownRpcCall.requestKey("api", "{\"taskId\":\"t1\"}"));
        assertEquals("api|groundId=g1", OmegakoiTownRpcCall.requestKey("api", "{\"groundId\":\"g1\"}"));
        assertEquals("api|questId=q1", OmegakoiTownRpcCall.requestKey("api", "{\"questId\":\"q1\",\"scenarioId\":\"s1\"}"));
        assertEquals("api|scenarioId=s1", OmegakoiTownRpcCall.requestKey("api", "{\"scenarioId\":\"s1\"}"));
        assertEquals("api|id=123", OmegakoiTownRpcCall.requestKey("api", "{\"id\":123}"));
    }
}
