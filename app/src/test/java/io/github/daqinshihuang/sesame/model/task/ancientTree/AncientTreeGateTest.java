package io.github.daqinshihuang.sesame.model.task.ancientTree;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class AncientTreeGateTest {

    @Test
    public void resultClassificationKeepsAncientTreeSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                AncientTreeRequestGate.classify("{\"resultCode\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                AncientTreeRequestGate.classify("{\"resultCode\":\"200\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                AncientTreeRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                AncientTreeRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                AncientTreeRequestGate.classify("{\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                AncientTreeRequestGate.classify("{\"memo\":\"验证后继续\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                AncientTreeRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                AncientTreeRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                AncientTreeRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                AncientTreeRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                AncientTreeRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                AncientTreeRequestGate.classify("{\"memo\":\"已保护\"}"));
        // 单项目/单城市上限与能量不足只停当前项目，不熔断整轮
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                AncientTreeRequestGate.classify("{\"memo\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                AncientTreeRequestGate.classify("{\"memo\":\"次数已满\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                AncientTreeRequestGate.classify("{\"memo\":\"能量不足\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                AncientTreeRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                AncientTreeRequestGate.classify("{\"memo\":\"系统繁忙\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                AncientTreeRequestGate.classify("{\"resultCode\":\"TIMEOUT\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                AncientTreeRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                AncientTreeRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                AncientTreeRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                AncientTreeRequestGate.classify("{\"serverGuardReplay\":true,\"resultCode\":\"1009\",\"memo\":\"人气太旺\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                AncientTreeRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                AncientTreeRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(30, AncientTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TREE_PROJECT));
        assertEquals(30, AncientTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TREE_PROTECT));
        assertEquals(20, AncientTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TREE_DISTRICT));
        assertEquals(10, AncientTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TREE_HOME));
        assertEquals(10, AncientTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TREE_EXCHANGE));
        assertEquals(6, AncientTreeRequestGate.maxAttemptsFor(MemberActionBudget.CAT_TREE_OTHER));
    }

    @Test
    public void categoryMappingCoversAllTreeEndpoints() {
        assertEquals(MemberActionBudget.CAT_TREE_HOME,
                AncientTreeRpcCall.categoryOf("alipay.greenmatrix.rpc.h5.ancienttree.homePage",
                        "[{\"selectCityCode\":\"330100\"}]"));
        assertEquals(MemberActionBudget.CAT_TREE_DISTRICT,
                AncientTreeRpcCall.categoryOf("alipay.greenmatrix.rpc.h5.ancienttree.districtDetail",
                        "[{\"districtCode\":\"330102\"}]"));
        assertEquals(MemberActionBudget.CAT_TREE_PROJECT,
                AncientTreeRpcCall.categoryOf("alipay.greenmatrix.rpc.h5.ancienttree.projectDetail",
                        "[{\"ancientTreeProjectId\":\"p1\"}]"));
        assertEquals(MemberActionBudget.CAT_TREE_PROTECT,
                AncientTreeRpcCall.categoryOf("alipay.greenmatrix.rpc.h5.ancienttree.protect",
                        "[{\"ancientTreeActivityId\":\"a1\",\"ancientTreeProjectId\":\"p1\"}]"));
        assertEquals(MemberActionBudget.CAT_TREE_EXCHANGE,
                AncientTreeRpcCall.categoryOf("alipay.antforest.forest.h5.queryTreeItemsForExchange",
                        "[{\"cityCode\":\"330100\"}]"));
        assertEquals(MemberActionBudget.CAT_TREE_OTHER,
                AncientTreeRpcCall.categoryOf("com.alipay.unknown.api", ""));
        assertEquals(MemberActionBudget.CAT_TREE_OTHER, AncientTreeRpcCall.categoryOf(null, null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", AncientTreeRpcCall.requestKey("api", ""));
        assertEquals("api", AncientTreeRpcCall.requestKey("api", null));
        assertEquals("api", AncientTreeRpcCall.requestKey(" api ", ""));
        assertEquals("api|districtCode=330102",
                AncientTreeRpcCall.requestKey("api", "{\"districtCode\":\"330102\"}"));
        assertEquals("api|ancientTreeProjectId=p1",
                AncientTreeRpcCall.requestKey("api", "{\"ancientTreeProjectId\":\"p1\",\"cityCode\":\"330100\"}"));
        assertEquals("api|ancientTreeActivityId=a1",
                AncientTreeRpcCall.requestKey("api",
                        "{\"ancientTreeActivityId\":\"a1\",\"ancientTreeProjectId\":\"p1\"}"));
        assertEquals("api|selectCityCode=330100",
                AncientTreeRpcCall.requestKey("api", "{\"cityCode\":\"330100\",\"selectCityCode\":\"330100\"}"));
        assertEquals("api|projectId=123",
                AncientTreeRpcCall.requestKey("api", "{\"projectId\":123}"));
    }
}
