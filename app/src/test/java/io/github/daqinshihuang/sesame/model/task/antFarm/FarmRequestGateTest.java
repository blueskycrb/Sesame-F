package io.github.daqinshihuang.sesame.model.task.antFarm;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberResultPolicy;

public class FarmRequestGateTest {

    @Test
    public void resultClassificationKeepsFarmSemantics() {
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FarmRequestGate.classify("{\"memo\":\"SUCCESS\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FarmRequestGate.classify("{\"success\":true,\"desc\":\"处理成功\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FarmRequestGate.classify("{\"resultCode\":\"100\"}"));
        assertEquals(MemberResultPolicy.Outcome.SUCCESS,
                FarmRequestGate.classify("{\"code\":\"100000000\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                FarmRequestGate.classify("{\"resultCode\":\"1009\"}"));
        assertEquals(MemberResultPolicy.Outcome.RISK_CONTROL,
                FarmRequestGate.classify("{\"memo\":\"验证后继续\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                FarmRequestGate.classify("{\"resultCode\":\"400000040\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNSUPPORTED,
                FarmRequestGate.classify("{\"memo\":\"不支持rpc调用\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                FarmRequestGate.classify("{\"resultCode\":\"1004\"}"));
        assertEquals(MemberResultPolicy.Outcome.TERMINAL,
                FarmRequestGate.classify("{\"memo\":\"活动已结束\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                FarmRequestGate.classify("{\"resultCode\":\"102\"}"));
        assertEquals(MemberResultPolicy.Outcome.SERVER_BUSY,
                FarmRequestGate.classify("{\"memo\":\"服务器正在开小差\"}"));
        // 上限/幂等类按收尾处理，不熔断整轮（同一轮还有其它任务/好友/家庭步骤）
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FarmRequestGate.classify("{\"success\":false,\"memo\":\"已领取\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FarmRequestGate.classify("{\"memo\":\"今日上限\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FarmRequestGate.classify("{\"memo\":\"已领完\"}"));
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FarmRequestGate.classify("{\"resultCode\":\"ALREADY_DONE\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                FarmRequestGate.classify("{\"resultCode\":\"3000\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                FarmRequestGate.classify("{\"memo\":\"网络超时\"}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FarmRequestGate.classify("{}"));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FarmRequestGate.classify((String) null));
        // ServerGuard 本地冷却回放不是新的服务端失败：不累计熔断
        assertEquals(MemberResultPolicy.Outcome.ALREADY_DONE,
                FarmRequestGate.classify("{\"serverGuardReplay\":true,\"error\":1009,\"errorMessage\":\"人气太旺啦\"}"));
        assertEquals(MemberResultPolicy.Outcome.RETRYABLE,
                FarmRequestGate.classify("  "));
        assertEquals(MemberResultPolicy.Outcome.UNKNOWN,
                FarmRequestGate.classify("not-json"));
    }

    @Test
    public void sameKeyAttemptsFollowCategory() {
        assertEquals(100, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_GAME));
        assertEquals(80, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_FEED));
        assertEquals(60, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_FRIEND));
        assertEquals(60, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_TASK));
        assertEquals(60, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_KITCHEN));
        assertEquals(40, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_CHICKEN));
        assertEquals(30, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_HOME));
        assertEquals(30, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_DONATE));
        assertEquals(20, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_HARVEST));
        assertEquals(6, FarmRequestGate.maxAttemptsFor(MemberActionBudget.CAT_FARM_OTHER));
    }

    @Test
    public void categoryMappingCoversAllRpcFamilies() {
        assertEquals(MemberActionBudget.CAT_FARM_TASK,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.listFarmTask", "{\"sceneCode\":\"ANTFARM\"}"));
        assertEquals(MemberActionBudget.CAT_FARM_KITCHEN,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.listFarmTask", "{\"sceneCode\":\"ANTFARM_AI_KITCHEN_TASK\"}"));
        assertEquals(MemberActionBudget.CAT_FARM_GAME,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.listFarmTask", "{\"taskSceneCode\":\"ANTFARM_DAILY_DRAW_TASK\"}"));
        assertEquals(MemberActionBudget.CAT_FARM_CHICKEN,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.listFarmTask", "{\"taskSceneCode\":\"ANTFARM_FAMILY_TASK\"}"));
        assertEquals(MemberActionBudget.CAT_FARM_KITCHEN,
                AntFarmRpcCall.categoryOf("com.alipay.antieptask.finishTaskantfarm", ""));
        assertEquals(MemberActionBudget.CAT_FARM_TASK,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.doFarmTask", "{\"bizKey\":\"x\"}"));
        assertEquals(MemberActionBudget.CAT_FARM_HOME,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.enterFarm", ""));
        assertEquals(MemberActionBudget.CAT_FARM_HOME,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.syncAnimalStatus", ""));
        assertEquals(MemberActionBudget.CAT_FARM_FEED,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.feedAnimal", ""));
        assertEquals(MemberActionBudget.CAT_FARM_FEED,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.useFarmTool", ""));
        assertEquals(MemberActionBudget.CAT_FARM_HARVEST,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.harvestProduce", ""));
        assertEquals(MemberActionBudget.CAT_FARM_HARVEST,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.collectManurePot", ""));
        assertEquals(MemberActionBudget.CAT_FARM_FRIEND,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.feedFriendAnimal", ""));
        assertEquals(MemberActionBudget.CAT_FARM_FRIEND,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.visitFriend", ""));
        assertEquals(MemberActionBudget.CAT_FARM_FRIEND,
                AntFarmRpcCall.categoryOf("com.alipay.antiep.inviteP2P", ""));
        assertEquals(MemberActionBudget.CAT_FARM_KITCHEN,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.enterKitchen", ""));
        assertEquals(MemberActionBudget.CAT_FARM_KITCHEN,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.cookAiKitchen", ""));
        assertEquals(MemberActionBudget.CAT_FARM_CHICKEN,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.enterFamily", ""));
        assertEquals(MemberActionBudget.CAT_FARM_CHICKEN,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.queryChickenDiary", ""));
        assertEquals(MemberActionBudget.CAT_FARM_GAME,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.drawMachine", ""));
        assertEquals(MemberActionBudget.CAT_FARM_GAME,
                AntFarmRpcCall.categoryOf("com.alipay.charitygamecenter.getMallHome", ""));
        assertEquals(MemberActionBudget.CAT_FARM_GAME,
                AntFarmRpcCall.categoryOf("alipay.content.reading.life.deliver.module", ""));
        assertEquals(MemberActionBudget.CAT_FARM_GAME,
                AntFarmRpcCall.categoryOf("com.alipay.antiep.itemList", ""));
        assertEquals(MemberActionBudget.CAT_FARM_DONATE,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.getCharityAccount", ""));
        assertEquals(MemberActionBudget.CAT_FARM_DONATE,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.donation", ""));
        // 好友榜是好友数据分页，归好友分类；归捐蛋会十几轮把 140 次额度吃光，扫描被拒后通知赶鸡静默失效
        assertEquals(MemberActionBudget.CAT_FARM_FRIEND,
                AntFarmRpcCall.categoryOf("com.alipay.antfarm.rankingList", ""));
        assertEquals(MemberActionBudget.CAT_FARM_OTHER,
                AntFarmRpcCall.categoryOf("com.alipay.unknown.api", ""));
        assertEquals(MemberActionBudget.CAT_FARM_OTHER, AntFarmRpcCall.categoryOf(null, null));
    }

    @Test
    public void requestKeyCombinesMethodAndDetail() {
        assertEquals("api", AntFarmRpcCall.requestKey("api", ""));
        assertEquals("api", AntFarmRpcCall.requestKey("api", null));
        assertEquals("api|bizKey=1", AntFarmRpcCall.requestKey("api", "bizKey=1"));
        assertEquals("api|bizKey=1", AntFarmRpcCall.requestKey("api", " bizKey=1 "));
    }
}
