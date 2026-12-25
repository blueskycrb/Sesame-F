package io.github.daqinshihuang.sesame.model.task.plantingFlowers;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class PlantingFlowersGateTest {

    @Test
    public void jsonClassificationKeepsPlantedFlowersSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                PlantingFlowersRequestGate.classify("{\"code\":200}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                PlantingFlowersRequestGate.classify("{\"data\":{\"code\":200}}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                PlantingFlowersRequestGate.classify("{\"code\":500,\"message\":\"非法访问\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                PlantingFlowersRequestGate.classify("{\"code\":500,\"message\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                PlantingFlowersRequestGate.classify("{\"code\":401,\"message\":\"token失效\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                PlantingFlowersRequestGate.classify("{\"code\":500,\"message\":\"已达上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                PlantingFlowersRequestGate.classify("{\"code\":500,\"message\":\"系统繁忙\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                PlantingFlowersRequestGate.classify("{\"code\":500,\"message\":\"活动结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                PlantingFlowersRequestGate.classify("{\"serverGuardReplay\":true,\"code\":500}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                PlantingFlowersRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                PlantingFlowersRequestGate.classify((String) null));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                PlantingFlowersRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                PlantingFlowersRequestGate.classify("ok"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                PlantingFlowersRequestGate.classify("{\"msg\":\"立即停止任何形式的非法访问\"}"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(2, PlantingFlowersRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PLANTING_AUTH));
        assertEquals(4, PlantingFlowersRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PLANTING_QUERY));
        assertEquals(4, PlantingFlowersRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PLANTING_ACTION));
        assertEquals(6, PlantingFlowersRequestGate.maxAttemptsFor(MemberActionBudget.CAT_PLANTING_OTHER));
    }

    @Test
    public void urlCategoryMappingCoversPlantingEndpoints() {
        assertEquals(MemberActionBudget.CAT_PLANTING_AUTH,
                PlantingFlowersRpcCall.categoryOf(
                        "https://plantingflowers.zhisanzhao.com/plantingFlowers/apiLogin/login?code=x",
                        "POST", "{}"));
        assertEquals(MemberActionBudget.CAT_PLANTING_QUERY,
                PlantingFlowersRpcCall.categoryOf(
                        "/plantingFlowers/api/signTask/querySignInStatus", "GET", null));
        assertEquals(MemberActionBudget.CAT_PLANTING_QUERY,
                PlantingFlowersRpcCall.categoryOf(
                        "/plantingFlowers/api/feedFactory/info", "GET", null));
        assertEquals(MemberActionBudget.CAT_PLANTING_ACTION,
                PlantingFlowersRpcCall.categoryOf(
                        "/plantingFlowers/api/signTask/finish2", "POST", "{}"));
        assertEquals(MemberActionBudget.CAT_PLANTING_ACTION,
                PlantingFlowersRpcCall.categoryOf(
                        "/plantingFlowers/api/water/coffeeTree", "POST", "{}"));
        assertEquals(MemberActionBudget.CAT_PLANTING_OTHER,
                PlantingFlowersRpcCall.categoryOf(
                        "https://my.pool.example/push/uid1", "GET", null));
    }

    @Test
    public void requestKeyCarriesMethodPathAndBodyPrefix() {
        assertEquals("POST /plantingFlowers/api/signTask/finish2|{\"a\":1}",
                PlantingFlowersRpcCall.requestKey(
                        "https://plantingflowers.zhisanzhao.com/plantingFlowers/api/signTask/finish2",
                        "POST", "{\"a\":1}"));
        assertEquals("GET /plantingFlowers/api/feedFactory/info",
                PlantingFlowersRpcCall.requestKey(
                        "https://plantingflowers.zhisanzhao.com/plantingFlowers/api/feedFactory/info",
                        "GET", null));
        assertEquals("/plantingFlowers/api/feedFactory/info",
                PlantingFlowersRpcCall.pathOf(
                        "https://plantingflowers.zhisanzhao.com/plantingFlowers/api/feedFactory/info?x=1"));
    }
}
