package io.github.daqinshihuang.sesame.model.task.greenFinance;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class GreenFinanceGateTest {

    @Test
    public void resultClassificationKeepsGreenFinanceSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                GreenFinanceRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                GreenFinanceRequestGate.classify("{\"isSuccess\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"100\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                GreenFinanceRequestGate.classify("{\"code\":\"100000000\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                GreenFinanceRequestGate.classify("{\"memo\":\"验证后继续\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                GreenFinanceRequestGate.classify("{\"memo\":\"操作频繁\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                GreenFinanceRequestGate.classify("{\"memo\":\"不支持rpc\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                GreenFinanceRequestGate.classify("{\"memo\":\"[20000701]规则检查失败\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                GreenFinanceRequestGate.classify("{\"memo\":\"参数非法\"}"));
        assertEquals(MemberResultPolicy.Outcome.QUOTA_LIMIT,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"600000027\"}"));
        assertEquals(MemberResultPolicy.Outcome.QUOTA_LIMIT,
                GreenFinanceRequestGate.classify("{\"memo\":\"今日上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.QUOTA_LIMIT,
                GreenFinanceRequestGate.classify("{\"memo\":\"次数已用完\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                GreenFinanceRequestGate.classify("{\"code\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                GreenFinanceRequestGate.classify("{\"memo\":\"服务器正在开小差\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceRequestGate.classify("{\"memo\":\"已签到\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceRequestGate.classify("{\"memo\":\"已打卡\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceRequestGate.classify("{\"memo\":\"已领取\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                GreenFinanceRequestGate.classify("{\"resultCode\":\"3000\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                GreenFinanceRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                GreenFinanceRequestGate.classify("{}"));
        // submitTick 类回包 success=true 但 result=false 不能算成功
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                GreenFinanceRequestGate.classify("{\"success\":true,\"result\":false}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                GreenFinanceRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                GreenFinanceRequestGate.classify("{\"serverGuardReplay\":true,\"error\":1009,\"errorMessage\":\"人气太旺啦\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                GreenFinanceRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                GreenFinanceRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(120, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_STEAL));
        assertEquals(80, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_COLLECT));
        assertEquals(80, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_TASK));
        assertEquals(60, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_TICK));
        assertEquals(40, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_SIGN));
        assertEquals(40, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_DONATE));
        assertEquals(40, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_CAMP));
        assertEquals(30, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_PROVE));
        assertEquals(30, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_HOME));
        assertEquals(6, GreenFinanceRequestGate.maxAttemptsFor(MemberActionBudget.CAT_GF_OTHER));
    }

    @Test
    public void categoryMappingCoversAllGreenFinanceFamilies() {
        assertEquals(MemberActionBudget.CAT_GF_HOME,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinancePageQueryService.indexV2", ""));
        assertEquals(MemberActionBudget.CAT_GF_COLLECT,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.service.GreenFinancePointCollectService.batchSelfCollect", ""));
        assertEquals(MemberActionBudget.CAT_GF_STEAL,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.service.GreenFinancePointCollectService.batchSteal", ""));
        assertEquals(MemberActionBudget.CAT_GF_STEAL,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.service.GreenFinanceUserInteractionQueryService.queryRankingList", ""));
        assertEquals(MemberActionBudget.CAT_GF_STEAL,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.service.GreenFinanceUserInteractionQueryService.queryGuestIndexPoints", ""));
        assertEquals(MemberActionBudget.CAT_GF_SIGN,
                GreenFinanceRpcCall.categoryOf("com.alipay.loanpromoweb.promo.signin.query", ""));
        assertEquals(MemberActionBudget.CAT_GF_SIGN,
                GreenFinanceRpcCall.categoryOf("com.alipay.loanpromoweb.promo.signin.trigger", ""));
        assertEquals(MemberActionBudget.CAT_GF_TICK,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceTickService.queryUserTickItem", ""));
        assertEquals(MemberActionBudget.CAT_GF_TICK,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceTickService.submitTick", ""));
        assertEquals(MemberActionBudget.CAT_GF_DONATE,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinancePageQueryService.queryExpireMcaPoint", ""));
        assertEquals(MemberActionBudget.CAT_GF_DONATE,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceDonationService.queryAllDonationProjectNew", ""));
        assertEquals(MemberActionBudget.CAT_GF_DONATE,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceDonationService.donation", ""));
        assertEquals(MemberActionBudget.CAT_GF_TASK,
                GreenFinanceRpcCall.categoryOf("com.alipay.loanpromoweb.promo.task.taskQuery", ""));
        assertEquals(MemberActionBudget.CAT_GF_TASK,
                GreenFinanceRpcCall.categoryOf("com.alipay.loanpromoweb.promo.task.taskTrigger", ""));
        assertEquals(MemberActionBudget.CAT_GF_CAMP,
                GreenFinanceRpcCall.categoryOf("com.alipay.loanpromoweb.promo.camp.queryPrizes", ""));
        assertEquals(MemberActionBudget.CAT_GF_CAMP,
                GreenFinanceRpcCall.categoryOf("com.alipay.loanpromoweb.promo.camp.trigger", ""));
        assertEquals(MemberActionBudget.CAT_GF_PROVE,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceProveTaskService.consultProveTaskList", ""));
        assertEquals(MemberActionBudget.CAT_GF_PROVE,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceProveTaskService.proveTask", ""));
        assertEquals(MemberActionBudget.CAT_GF_PROVE,
                GreenFinanceRpcCall.categoryOf(
                        "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceProveTaskService.queryProveTaskStatus", ""));
        assertEquals(MemberActionBudget.CAT_GF_OTHER,
                GreenFinanceRpcCall.categoryOf("com.alipay.unknown.api", ""));
        assertEquals(MemberActionBudget.CAT_GF_OTHER, GreenFinanceRpcCall.categoryOf(null, null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", GreenFinanceRpcCall.requestKey("api", ""));
        assertEquals("api", GreenFinanceRpcCall.requestKey("api", null));
        assertEquals("api", GreenFinanceRpcCall.requestKey(" api ", ""));
        assertEquals("api|appletId=AP1", GreenFinanceRpcCall.requestKey("api", "{\"appletId\":\"AP1\"}"));
        assertEquals("api|sceneId=PLAY1", GreenFinanceRpcCall.requestKey("api", "{\"sceneId\":\"PLAY1\"}"));
        assertEquals("api|taskCenId=9", GreenFinanceRpcCall.requestKey("api", "{\"taskCenId\":\"9\"}"));
        assertEquals("api|guestUid=u2", GreenFinanceRpcCall.requestKey("api", "{\"guestUid\":\"u2\"}"));
        assertEquals("api|startIndex=20", GreenFinanceRpcCall.requestKey("api", "{\"startIndex\":20}"));
    }
}
