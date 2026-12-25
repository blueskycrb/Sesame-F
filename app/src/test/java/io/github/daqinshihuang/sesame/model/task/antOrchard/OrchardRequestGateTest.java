package io.github.daqinshihuang.sesame.model.task.antOrchard;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class OrchardRequestGateTest {

    @Test
    public void resultClassificationKeepsOrchardSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OrchardRequestGate.classify("{\"success\":true}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OrchardRequestGate.classify("{\"resultCode\":\"100\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OrchardRequestGate.classify("{\"code\":\"100000000\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OrchardRequestGate.classify("{\"errCode\":\"0\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OrchardRequestGate.classify("{\"orchardResultCode\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OrchardRequestGate.classify("{\"memo\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                OrchardRequestGate.classify("{\"ret\":[\"SUCCESS::调用成功\"]}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OrchardRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OrchardRequestGate.classify("{\"memo\":\"验证后继续\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                OrchardRequestGate.classify("{\"errorMsg\":\"cheating traffic\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                OrchardRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                OrchardRequestGate.classify("{\"memo\":\"不支持rpc调用\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                OrchardRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                OrchardRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                OrchardRequestGate.classify("{\"resultCode\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                OrchardRequestGate.classify("{\"memo\":\"服务器正在开小差\"}"));
        // 上限/幂等类按收尾处理，不熔断整轮（同一轮还有任务/好友/活动步骤）
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OrchardRequestGate.classify("{\"success\":false,\"memo\":\"已领取\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OrchardRequestGate.classify("{\"memo\":\"今日上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OrchardRequestGate.classify("{\"memo\":\"已领完\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OrchardRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        // 已在队伍 / 广告位当日上限属于幂等收尾
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OrchardRequestGate.classify("{\"success\":false,\"resultCode\":\"H54\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OrchardRequestGate.classify("{\"success\":false,\"errCode\":\"602\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OrchardRequestGate.classify("{\"resultCode\":\"3000\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OrchardRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OrchardRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OrchardRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                OrchardRequestGate.classify("{\"serverGuardReplay\":true,\"error\":1009,\"errorMessage\":\"人气太旺啦\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                OrchardRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                OrchardRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(240, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_CARE));
        assertEquals(120, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_GAME));
        assertEquals(100, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_DRAW));
        assertEquals(80, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_AD));
        assertEquals(80, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_TASK));
        assertEquals(60, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_FRIEND));
        assertEquals(60, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_ACTIVITY));
        assertEquals(40, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_HOME));
        assertEquals(40, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_HARVEST));
        assertEquals(6, OrchardRequestGate.maxAttemptsFor(MemberActionBudget.CAT_ORCHARD_OTHER));
    }

    @Test
    public void categoryMappingCoversAllOrchardFamilies() {
        assertEquals(MemberActionBudget.CAT_ORCHARD_HOME,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardIndex", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_HOME,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.orchardSyncIndex", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_HOME,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.extraInfoGet", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_HOME,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardSeedList", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_CARE,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardSpreadManure", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_CARE,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.mowGrassInfo", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_CARE,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.batchHireAnimal", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_CARE,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.switchPlantScene", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_HARVEST,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardSelectSeed", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_HARVEST,
                AntOrchardRpcCall.categoryOf("mtop.tmall.farm.commonapi.get", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardListTask", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardSign", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.doFarmTask", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antiep.finishTask", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antiep.receiveTaskAward", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antieptask.listTaskantorchard", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antieptask.finishTaskantorchard", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_TASK,
                AntOrchardRpcCall.categoryOf("com.alipay.antieptask.receiveTaskAwardantorchard", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_FRIEND,
                AntOrchardRpcCall.categoryOf("com.alipay.antiep.achieveBeShareP2P", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_FRIEND,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.receiveOrchardVisitAward", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_FRIEND,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardGetTeamInfo", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_FRIEND,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarm.orchardJoinTeam", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_DRAW,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.drawLottery", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_DRAW,
                AntOrchardRpcCall.categoryOf("com.alipay.antfarmlite.choosePrize", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_DRAW,
                AntOrchardRpcCall.categoryOf("com.alipay.antiepdrawprod.enterDrawActivityantorchard", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_DRAW,
                AntOrchardRpcCall.categoryOf("com.alipay.antiepdrawprod.drawantorchard", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_DRAW,
                AntOrchardRpcCall.categoryOf("com.alipay.antiepdrawprod.batchDrawantorchard", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_DRAW,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.querySupportAgriActivity", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_DRAW,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.claimSupportAgriReward", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_ACTIVITY,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.querySubplotsActivity", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_ACTIVITY,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.triggerSubplotsActivity", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_ACTIVITY,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.receiveOrchardRights", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_ACTIVITY,
                AntOrchardRpcCall.categoryOf("com.alipay.yebbffweb.needle.yebHome.moneyTree.trigger", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_ACTIVITY,
                AntOrchardRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.v3.yebPlantSceneRevenuePage", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_AD,
                AntOrchardRpcCall.categoryOf("com.alipay.adtask.biz.mobilegw.service.interaction.create", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_AD,
                AntOrchardRpcCall.categoryOf("com.alipay.adexchange.ad.facade.xlightPlugin", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_GAME,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.queryGameCenter", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_GAME,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.noticeGame", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_GAME,
                AntOrchardRpcCall.categoryOf("com.alipay.antorchard.smashedGoldenEgg", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_GAME,
                AntOrchardRpcCall.categoryOf("com.alipay.charitygamecenter.queryOptionalPlay", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_GAME,
                AntOrchardRpcCall.categoryOf("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserAction", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_GAME,
                AntOrchardRpcCall.categoryOf("com.alipay.gameevent.biz.rpc.submitEvent", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_OTHER,
                AntOrchardRpcCall.categoryOf("com.alipay.unknown.api", ""));
        assertEquals(MemberActionBudget.CAT_ORCHARD_OTHER, AntOrchardRpcCall.categoryOf(null, null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", AntOrchardRpcCall.requestKey("api", ""));
        assertEquals("api", AntOrchardRpcCall.requestKey("api", null));
        assertEquals("api|bizKey=1", AntOrchardRpcCall.requestKey("api", "bizKey=1"));
        assertEquals("api|bizKey=1", AntOrchardRpcCall.requestKey("api", " bizKey=1 "));
    }
}
