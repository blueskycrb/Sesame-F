package io.github.daqinshihuang.sesame.model.task.protectEcology;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class ProtectEcologyGateTest {

    @Test
    public void resultClassificationKeepsProtectSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"200\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                ProtectEcologyRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ProtectEcologyRequestGate.classify("{\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ProtectEcologyRequestGate.classify("{\"memo\":\"验证后继续\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                ProtectEcologyRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                ProtectEcologyRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ProtectEcologyRequestGate.classify("{\"memo\":\"已保护\"}"));
        // 单项目上限与能量不足只停当前项目，不熔断整轮
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ProtectEcologyRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"600000027\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ProtectEcologyRequestGate.classify("{\"memo\":\"能量不足\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                ProtectEcologyRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                ProtectEcologyRequestGate.classify("{\"memo\":\"服务器正在开小差\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                ProtectEcologyRequestGate.classify("{\"resultCode\":\"TIMEOUT\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                ProtectEcologyRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ProtectEcologyRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ProtectEcologyRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                ProtectEcologyRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":\"1009\",\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                ProtectEcologyRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                ProtectEcologyRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(60, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_EXCHANGE));
        assertEquals(60, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_TREE));
        assertEquals(60, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_OCEAN));
        assertEquals(60, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_OCEANEX));
        assertEquals(40, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_COOP));
        assertEquals(40, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_COOPWATER));
        assertEquals(30, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_CARBON));
        assertEquals(30, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_PK));
        assertEquals(20, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_HOME));
        assertEquals(6, ProtectEcologyRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PROTECT_OTHER));
    }

    @Test
    public void categoryMappingCoversAllProtectFamilies() {
        assertEquals(MemberActionBudget.CAT_PROTECT_COOP,
                ProtectEcologyRpcCall.categoryOf("alipay.antmember.forest.h5.queryUserCooperatePlantList", ""));
        assertEquals(MemberActionBudget.CAT_PROTECT_COOP,
                ProtectEcologyRpcCall.categoryOf("alipay.antmember.forest.h5.queryCooperatePlant",
                        "[{\"cooperationId\":\"c1\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_COOPWATER,
                ProtectEcologyRpcCall.categoryOf("alipay.antmember.forest.h5.cooperateWater",
                        "[{\"cooperationId\":\"c1\",\"energyCount\":100}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_COOPWATER,
                ProtectEcologyRpcCall.categoryOf("alipay.antmember.forest.h5.queryCooperateRank",
                        "[{\"bizType\":\"D\",\"cooperationId\":\"c1\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_HOME,
                ProtectEcologyRpcCall.categoryOf("alipay.antmember.forest.h5.queryAreaTrees", ""));
        assertEquals(MemberActionBudget.CAT_PROTECT_HOME,
                ProtectEcologyRpcCall.categoryOf("alipay.antforest.forest.h5.queryTreeItemsForExchange",
                        "[{\"applyActions\":\"AVAILABLE\",\"itemTypes\":\"project\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_TREE,
                ProtectEcologyRpcCall.categoryOf("alipay.antforest.forest.h5.queryTreeForExchange",
                        "[{\"projectId\":\"12\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_EXCHANGE,
                ProtectEcologyRpcCall.categoryOf("alipay.antmember.forest.h5.exchangeTree",
                        "[{\"projectId\":12}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_EXCHANGE,
                ProtectEcologyRpcCall.categoryOf("alipay.antforest.forest.h5.applyGoldAnimalCert",
                        "[{\"projectId\":\"12\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_CARBON,
                ProtectEcologyRpcCall.categoryOf("com.alipay.charityactivity.rubick.rpc.h5.doRubickActivity",
                        "[{\"actionCode\":\"marathonHome\",\"activityId\":\"a1\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_PK,
                ProtectEcologyRpcCall.categoryOf("com.alipay.charityactivity.rubick.rpc.h5.doRubickActivity",
                        "[{\"actionCode\":\"pkSeason2Home\",\"activityId\":\"pk4Level1\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_PK,
                ProtectEcologyRpcCall.categoryOf("alipay.antforest.forest.h5.activity.doRubickActivity",
                        "[{\"actionCode\":\"queryTreeMap\",\"activityId\":\"pkSeason4\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_OCEAN,
                ProtectEcologyRpcCall.categoryOf("alipay.antocean.ocean.h5.queryCultivationList", ""));
        assertEquals(MemberActionBudget.CAT_PROTECT_OCEAN,
                ProtectEcologyRpcCall.categoryOf("alipay.antocean.ocean.h5.queryCultivationDetail",
                        "[{\"cultivationCode\":\"b1\",\"projectCode\":\"p1\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_OCEANEX,
                ProtectEcologyRpcCall.categoryOf("alipay.antocean.ocean.h5.exchangeTree",
                        "[{\"cultivationCode\":\"b1\",\"projectCode\":\"p1\"}]"));
        assertEquals(MemberActionBudget.CAT_PROTECT_OTHER,
                ProtectEcologyRpcCall.categoryOf("com.alipay.unknown.api", ""));
        assertEquals(MemberActionBudget.CAT_PROTECT_OTHER, ProtectEcologyRpcCall.categoryOf(null, null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", ProtectEcologyRpcCall.requestKey("api", ""));
        assertEquals("api", ProtectEcologyRpcCall.requestKey("api", null));
        assertEquals("api", ProtectEcologyRpcCall.requestKey(" api ", ""));
        assertEquals("api|projectId=123", ProtectEcologyRpcCall.requestKey("api", "{\"projectId\":123}"));
        assertEquals("api|projectId=p1", ProtectEcologyRpcCall.requestKey("api", "{\"projectId\":\"p1\"}"));
        assertEquals("api|cultivationCode=b1", ProtectEcologyRpcCall.requestKey("api", "{\"cultivationCode\":\"b1\"}"));
        assertEquals("api|cooperationId=c1", ProtectEcologyRpcCall.requestKey("api", "{\"cooperationId\":\"c1\"}"));
        assertEquals("api|activityId=a1", ProtectEcologyRpcCall.requestKey("api", "{\"activityId\":\"a1\"}"));
        assertEquals("api|actionCode=pkSeason2Home",
                ProtectEcologyRpcCall.requestKey("api", "{\"actionCode\":\"pkSeason2Home\"}"));
    }
}
