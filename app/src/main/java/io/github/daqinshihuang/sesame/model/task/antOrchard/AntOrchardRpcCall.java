package io.github.daqinshihuang.sesame.model.task.antOrchard;

import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.base.TaskAlternative;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.RandomUtil;
import io.github.daqinshihuang.sesame.util.StringUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

public class AntOrchardRpcCall {

    private static final String VERSION = "20250812.01";

    public static String orchardIndex() {
        return call("com.alipay.antfarm.orchardIndex", "[{\"inHomepage\":\"true\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String mowGrassInfo() {
        return call("com.alipay.antorchard.mowGrassInfo", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"showRanking\":true,\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String batchHireAnimalRecommend(String orchardUserId) {
        return call("com.alipay.antorchard.batchHireAnimalRecommend", "[{\"orchardUserId\":\"" + orchardUserId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"sceneType\":\"weed\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", orchardUserId);
    }

    public static String batchHireAnimal(List<String> recommendGroupList) {
        return call("com.alipay.antorchard.batchHireAnimal", "[{\"recommendGroupList\":[" + String.join(",", recommendGroupList) + "],\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"sceneType\":\"weed\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", recommendGroupList == null ? "" : String.join(",", recommendGroupList));
    }

    public static String extraInfoGet() {
        return call("com.alipay.antorchard.extraInfoGet", "[{\"from\":\"entry\",\"requestType\":\"NORMAL\",\"sceneCode\":\"FUGUO\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String extraInfoSet() {
        return call("com.alipay.antorchard.extraInfoSet", "[{\"bizCode\":\"fertilizerPacket\",\"bizParam\":{\"action\":\"queryCollectFertilizerPacket\"},\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String querySubplotsActivity(String treeLevel) {
        return call("com.alipay.antorchard.querySubplotsActivity", "[{\"activityType\":[\"WISH\",\"BATTLE\",\"HELP_FARMER\",\"DEFOLIATION\",\"CAMP_TAKEOVER\"],\"inHomepage\":false,\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\"," + "\"source" + "\":\"ch_appcenter__chsub_9patch\",\"treeLevel\":\"" + treeLevel + "\",\"version\":\"" + VERSION + "\"}]", treeLevel);
    }

    public static String queryLimitedTimeChallenge() {
        return call("com.alipay.antorchard.querySubplotsActivity", "[{\"activityType\":[\"LIMITED_TIME_CHALLENGE\"],\"inHomepage\":true,\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"yaoqianshu_qiehuan\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String triggerSubplotsActivity(String activityId, String activityType, String optionKey) {
        return call("com.alipay.antorchard.triggerSubplotsActivity", "[{\"activityId\":\"" + activityId + "\",\"activityType\":\"" + activityType + "\",\"optionKey\":\"" + optionKey + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\"," + "\"source" + "\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", activityId);
    }

    public static String receiveOrchardRights(String activityId, String activityType) {
        return call("com.alipay.antorchard.receiveOrchardRights", "[{\"activityId\":\"" + activityId + "\",\"activityType\":\"" + activityType + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", activityId);
    }

    /* 七日礼包 */
    public static String drawLottery() {
        return call("com.alipay.antorchard.drawLottery", "[{\"lotteryScene\":\"receiveLotteryPlus\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    private static final String SUPPORT_AGRI_VERSION = "20261211.01";

    /** 农场懒加载入口：含助农活动入口 supportAgriInfo（期次、抽卡活动标识与可用刮卡数） */
    public static String orchardLazyIndex() {
        return call("com.alipay.antorchard.orchardLazyIndex",
                "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]", "");
    }

    /** 助农活动详情：累计施肥成就档位与可用刮卡数；periodId 为空时由服务端返回当前期次 */
    public static String querySupportAgriActivity(String periodId) {
        String p = periodId != null && !periodId.isEmpty()
                ? "\"periodId\":\"" + StringUtil.escapeJson(periodId) + "\"," : "";
        return call("com.alipay.antorchard.querySupportAgriActivity",
                "[{" + p + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]", periodId);
    }

    /** 助农刮卡活动资产查询（与官方打开弹窗调用一致，返回最新 drawAsset.blance） */
    public static String enterSupportAgriDraw(String activityId, String drawScene) {
        return call("com.alipay.antiepdrawprod.enterDrawActivityantorchard",
                "[{\"activityId\":\"" + StringUtil.escapeJson(activityId) + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"" + StringUtil.escapeJson(drawScene) + "\",\"source\":\"antorchard\",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]", activityId);
    }

    /** 助农一键连刮批量抽：服务端每批上限 5 张（调用方限制 times ≤ 5），返回 drawResultList 与最新 drawAsset */
    public static String batchDrawSupportAgri(String activityId, String drawScene, int times) {
        int safeTimes = Math.min(Math.max(times, 1), 5);
        return call("com.alipay.antiepdrawprod.batchDrawantorchard",
                "[{\"activityId\":\"" + StringUtil.escapeJson(activityId) + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"" + StringUtil.escapeJson(drawScene) + "\",\"source\":\"antorchard\",\"times\":" + safeTimes + ",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]", activityId);
    }

    /** 助农累计施肥成就领奖（官方入参为 periodId + stageId） */
    public static String claimSupportAgriReward(String periodId, String stageId) {
        return call("com.alipay.antorchard.claimSupportAgriReward",
                "[{\"periodId\":\"" + StringUtil.escapeJson(periodId) + "\",\"stageId\":\"" + StringUtil.escapeJson(stageId) + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]", stageId);
    }

    public static String orchardSyncIndex() {
        return call("com.alipay.antorchard.orchardSyncIndex", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"syncIndexTypes\":\"QUERY_MAIN_ACCOUNT_INFO\",\"version\":\"" + VERSION + "\"}]", "");
    }

    /**
     * 施肥。{@code plantScene} 必须是当前已切换到的场景（{@code main}/{@code yeb}）：
     * 报文里声明成别的场景，服务端会回 P03「平行场景信息异常」，余额宝(摇钱树)场景就施肥失败。
     */
    public static String orchardSpreadManure(String plantScene, Boolean useBatchSpread, String wua) {
        String useBatchSpreadStr = Boolean.TRUE.equals(useBatchSpread) ? "true" : "false";
        String scene = (plantScene == null || plantScene.isEmpty()) ? "main" : plantScene;
        return call("com.alipay.antfarm.orchardSpreadManure", "[{\"plantScene\":\"" + scene + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"useBatchSpread\":" + useBatchSpreadStr + ",\"version\":\"" + VERSION + "\",\"wua\":\"" + (wua != null ? wua : "") + "\"}]", scene);
    }

    /** 收取芭芭农场肥料厂肥料锅：sceneCode=ORCHARD，G03 表示该锅未达最低收取量。 */
    public static String collectManurePot(String manurePotNO) {
        String args = "[{\"manurePotNOs\":\"" + manurePotNO + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.collectManurePot", args, "");
    }

    public static String receiveTaskAward(String sceneCode, String taskType) {
        return call("com.alipay.antiep.receiveTaskAward", "[{\"ignoreLimit\":false,\"requestType\":\"NORMAL\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"taskType\":\"" + taskType + "\",\"version\":\"" + VERSION + "\"}]", sceneCode + "|" + taskType);
    }

    public static String orchardListTask() {
        return call("com.alipay.antfarm.orchardListTask", "[{\"plantHiddenMMC\":\"false\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String orchardSign() {
        return call("com.alipay.antfarm.orchardSign", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"signScene\":\"ANTFARM_ORCHARD_SIGN_V2\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String finishTask(String sceneCode, String taskType) {
        String userId = UserIdMap.getCurrentUid();
        String args = "[{\"outBizNo\":\"" + userId + System.currentTimeMillis() + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"ANTFARM_ORCHARD\",\"taskType\":\"" + taskType + "\",\"userId\":\"" + userId + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antiep.finishTask", args, taskType);
    }

    /**
     * 按 bizKey 完成任务（{@code com.alipay.antfarm.doFarmTask}）。
     * <p>乐园游戏类任务（taskId 形如 {@code ORCHARD_NCLY_*}、groupId {@code ORCHARD_NCLY_GAME_IAA} 等）
     * 服务端拒绝 {@code com.alipay.antiep.finishTask}（400000040 不支持rpc调用），与庄园抽抽乐同型；
     * 庄园的正解就是这条接口（2026-09-22 实测 cclyx / ipccl 前缀的游戏任务走它全部成功）。
     */
    public static String doFarmTask(String bizKey, String taskSceneCode) {
        // 另一种实现方案 payload 只剩一份实现，见 TaskAlternative.request（version 沿用本模块的 VERSION）。
        // 场景码必须传本模组的 ORCHARD：兜底默认是庄园的 ANTFARM，会被判"场景不合法"
        // TaskAlternative 是跨模块共享实现，这里在调用点套上农场闸门（预算/节拍/同 key 上限/熔断）。
        String api = "com.alipay.antfarm.doFarmTask";
        if (!OrchardRequestGate.allow(requestKey(api, bizKey), categoryOf(api, taskSceneCode))) {
            return "{}";
        }
        String resp;
        try {
            resp = TaskAlternative.request(bizKey, taskSceneCode, VERSION, "ORCHARD");
        } catch (Throwable t) {
            OrchardRequestGate.recordFailure();
            Log.record("芭芭农场 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            OrchardRequestGate.sleep();
            return "{}";
        }
        OrchardRequestGate.record(resp);
        OrchardRequestGate.sleep();
        return resp;
    }

    public static String triggerTbTask(String taskId, String taskPlantType) {
        return call("com.alipay.antfarm.triggerTbTask", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"taskId\":\"" + taskId + "\",\"taskPlantType\":\"" + taskPlantType + "\",\"version\":\"" + VERSION + "\"}]", taskId);
    }

    public static String orchardSeedList() {
        return call("com.alipay.antfarm.orchardSeedList", "[{\"from\":\"SEED_LIST\",\"page\":0,\"pvuuid\":\"" + System.currentTimeMillis() + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcollect__chsub_my-recentlyUsed\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String orchardSelectSeed(String seedCode) {
        return call("com.alipay.antfarm.orchardSelectSeed", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"seedCode\":\"" + seedCode + "\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", seedCode);
    }

    /* 砸金蛋 */
    public static String queryGameCenter() {
        return call("com.alipay.antorchard.queryGameCenter", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String noticeGame(String appId) {
        return call("com.alipay.antorchard.noticeGame", "[{\"appId\":\"" + appId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", appId);
    }

    public static String submitUserAction(String gameId) {
        return call("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserAction", "[{\"actionCode\":\"enterGame\",\"gameId\":\"" + gameId + "\",\"paladinxVersion\":\"2.0.13\",\"source\":\"gameFramework\"}]", gameId);
    }

    public static String submitUserPlayDurationAction(String gameAppId, String source) {
        return call("com.alipay.gamecenteruprod.biz.rpc.v3.submitUserPlayDurationAction", "[{\"gameAppId\":\"" + gameAppId + "\",\"playTime\":32,\"source\":\"" + source + "\",\"statisticTag\":\"\"}]", gameAppId);
    }

    public static String smashedGoldenEgg() {
        return call("com.alipay.antorchard.smashedGoldenEgg", "[{\"requestType\":\"NORMAL\",\"seneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }

    /* 助力好友 */
    public static String achieveBeShareP2P(String friendUserId) {
        String shareId = Base64.encodeToString((friendUserId + "-" + RandomUtil.getRandom(5) + "ANTFARM_ORCHARD_SHARE_P2P").getBytes(), Base64.NO_WRAP);
        String args = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM_ORCHARD_SHARE_P2P\",\"shareId\":\"" + shareId + "\",\"source\":\"share\"}]";
        return call("com.alipay.antiep.achieveBeShareP2P", args, friendUserId);
    }

    public static String switchPlantScene(String sceneName) {
        return call("com.alipay.antorchard.switchPlantScene", "[{\"plantScene\":\"" + StringUtil.escapeJson(sceneName) + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ANTFARM_ORCHARD\"}]", sceneName);
    }

    public static String choosePrize(String orderId) {
        return call("com.alipay.antfarmlite.choosePrize", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"sendOrderId\":\"" + orderId + "\",\"source\":\"ANTFARM_ORCHARD\"}]", orderId);
    }

    public static String yebPlantSceneRevenuePage() {
        // gamecenteruprod 系列接口不吃 sceneCode（那是 antorchard 系列的参数），传 ORCHARD 会被服务端
        // 判为 error 3000「系统出错」；同系列的 queryPointBallList 用极简参数即可
        return call("com.alipay.gamecenteruprod.biz.rpc.v3.yebPlantSceneRevenuePage", "[{}]", "");
    }

    public static String triggerYebMoneyTree() {
        return call("com.alipay.yebbffweb.needle.yebHome.moneyTree.trigger", "[{\"sceneType\":\"default\",\"type\":\"trigger\"}]", "");
    }

    /**
     * 领取回访奖励（旧参数，保留兼容；实际领奖走 {@link #queryOrchardVisitAward()} 探测后按需领取）
     */
    public static String receiveOrchardVisitAward() {
        // 2026-09-22 抓包（logs/chk_orchard 14:20:10）：官方报文带 diversionSource=DEFAULT；
        // 缺这个字段服务端回 102「参数异常」（模块 14:23 实测命中）
        return call("com.alipay.antorchard.receiveOrchardVisitAward", "[{\"diversionSource\":\"DEFAULT\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"ch_appcenter__chsub_9patch\",\"version\":\"" + VERSION + "\"}]", "");
    }


    public static String queryOptionalPlay() {
        String args1 = "[{\"bizType\":\"ANTORCHARD\",\"commonDegradeFilterRequest\":{\"appMode\":\"normal\",\"deviceLevel\":\"high\",\"initialized\":true,\"platform\":\"Android\",\"unityDeviceLevel\":\"high\"},\"playTypeList\":[\"TASK_TRIGGER\",\"TOP_UP_COUPON\"],\"recentAppRecordList\":[],\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.charitygamecenter.queryOptionalPlay", args1, "");
    }

    public static String receiveTaskAwardantorchard(int awardCountForReceive, String sceneCode, String taskType) {
        String args1 = "[{\"awardCountForReceive\":" + awardCountForReceive + ",\"ignoreLimit\":true,\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"antorchard\",\"taskType\":\"" + taskType + "\"}]";
        return call("com.alipay.antieptask.receiveTaskAwardantorchard", args1, taskType);
    }

    /**
     * 领取农场任务奖励（不带 awardCountForReceive）。
     *
     * @param taskType 任务类型
     * @param taskSceneCode 任务场景码，如 ANTORCHARD_DRAW_TIMES_TASK
     */
    public static String receiveTaskAwardantorchard(String taskType, String taskSceneCode) {
        String args1 = "[{\"ignoreLimit\":true,\"requestType\":\"RPC\",\"sceneCode\":\"" + taskSceneCode + "\",\"source\":\"antorchard\",\"taskType\":\"" + taskType + "\"}]";
        return call("com.alipay.antieptask.receiveTaskAwardantorchard", args1, taskType);
    }

    /**
     * 农场抽抽乐任务列表（阿肥寻宝记等按次抽奖任务）。
     */
    public static String orchardDrawListTask() {
        String args = "[{\"extend\":{\"appMode\":\"normal\"},\"requestType\":\"RPC\",\"sceneCode\":\"ANTORCHARD_DRAW_TIMES_TASK\",\"source\":\"antorchard\"}]";
        return call("com.alipay.antieptask.listTaskantorchard", args, "");
    }

    /* ============ 农场抽抽乐（阿肥寻宝记 / 农场抽抽乐普通版） ============ */

    /**
     * 农场抽抽乐-进入/查询活动
     */
    public static String enterDrawActivityantorchard(String activityId, String sceneCode, String source) {
        String args = "[{\"activityId\":\"" + activityId + "\",\"context\":{\"appMode\":\"normal\"},\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"" + source + "\"}]";
        return call("com.alipay.antiepdrawprod.enterDrawActivityantorchard", args, activityId);
    }

    /**
     * 农场抽抽乐-请求任务列表
     */
    public static String listTaskantorchard(String sceneCode, String source) {
        String args = "[{\"extend\":{\"appMode\":\"normal\"},\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"" + source + "\"}]";
        return call("com.alipay.antieptask.listTaskantorchard", args, sceneCode);
    }

    /**
     * 农场抽抽乐-领取任务奖励（与 {@link #receiveTaskAwardantorchard} 区分：抽抽乐场景无 awardCountForReceive 字段）
     */
    public static String receiveDrawTaskAwardantorchard(String sceneCode, String taskType) {
        String args = "[{\"ignoreLimit\":true,\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"antorchard\",\"taskType\":\"" + taskType + "\"}]";
        return call("com.alipay.antieptask.receiveTaskAwardantorchard", args, taskType);
    }

    /**
     * 农场抽抽乐-抽奖
     */
    public static String drawantorchard(String activityId, String sceneCode, String source, String userId) {
        String args = "[{\"activityId\":\"" + activityId + "\",\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"" + source + "\",\"userId\":\"" + userId + "\"}]";
        return call("com.alipay.antiepdrawprod.drawantorchard", args, activityId);
    }

    /**
     * 农场抽抽乐-同步抽奖次数
     */
    public static String drawSyncantorchard(String activityId, String source) {
        String args = "[{\"activityId\":\"" + activityId + "\",\"context\":{\"appMode\":\"INT\"},\"requestType\":\"RPC\",\"sceneCode\":\"ANTORCHARD_DRAW_TIMES\",\"source\":\"" + source + "\"}]";
        return call("com.alipay.antiepdrawprod.drawSyncantorchard", args, activityId);
    }

    /* ============ 助农刮刮乐（好农货抽抽乐 ORCHARD_GOODS_DRAW） ============ */

    /**
     * 助农刮刮乐-进入活动（返回本轮可刮次数 drawAsset.blance）。
     * <p>与农场抽抽乐（ANTORCHARD_DRAW_TIMES）是两个活动，sceneCode 必须用 ORCHARD_GOODS_DRAW。
     */
    public static String enterDrawActivityGoodsDraw(String activityId) {
        String args = "[{\"activityId\":\"" + activityId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD_GOODS_DRAW\",\"source\":\"antorchard\",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]";
        return call("com.alipay.antiepdrawprod.enterDrawActivityantorchard", args, activityId);
    }

    /**
     * 助农刮刮乐-单次刮刮乐（余额不足 5 次时用于清零）。
     */
    public static String drawGoodsDraw(String activityId) {
        String args = "[{\"activityId\":\"" + activityId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD_GOODS_DRAW\",\"source\":\"antorchard\",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]";
        return call("com.alipay.antiepdrawprod.drawantorchard", args, activityId);
    }

    /**
     * 助农刮刮乐-批量刮刮乐（一次刮 times 次，奖励直接到账）。
     */
    public static String batchDrawantorchard(String activityId, int times) {
        String args = "[{\"activityId\":\"" + activityId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD_GOODS_DRAW\",\"source\":\"antorchard\",\"times\":" + times + ",\"version\":\"" + SUPPORT_AGRI_VERSION + "\"}]";
        return call("com.alipay.antiepdrawprod.batchDrawantorchard", args, activityId);
    }

    /**
     * 农场抽抽乐-完成任务（小游戏/广告等 TODO 任务，尝试自动完成，失败由调用方拉黑）
     * 与 listTaskantorchard 同 facade(antieptask)，参数格式参照庄园 finishTaskopengreen
     */
    public static String finishTaskantorchard(String taskType, String sceneCode) {
        String taskTypeRandom = taskType + "_" + System.currentTimeMillis() + "_" + RandomUtil.getRandomString(8);
        String requestData = "[{\"outBizNo\":\"" + taskTypeRandom + "\",\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"antorchard\",\"taskType\":\"" + taskType + "\"}]";
        return call("com.alipay.antieptask.finishTaskantorchard", requestData, taskType);
    }

    /**
     * 农场抽抽乐-完成任务（互备腿：基于抓包证据，果园任务完成走 com.alipay.antiep.finishTask，NORMAL+userId+version 格式）
     */
    public static String finishTaskantorchardV2(String taskType, String sceneCode, String userId) {
        String outBizNo = userId + System.currentTimeMillis();
        String requestData = "[{\"outBizNo\":\"" + outBizNo + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"antorchard\",\"taskType\":\"" + taskType + "\",\"userId\":\"" + userId + "\",\"version\":\"20250812.01\"}]";
        return call("com.alipay.antiep.finishTask", requestData, taskType);
    }


    /**
     * 带参数的 orchardSyncIndex（适配第二个文件中的调用）
     * 注意：这里参数被忽略，调用无参版本
     */
    public static String orchardSyncIndex(String param) {
        return orchardSyncIndex();
    }

    /* ============ 农场广告类肥料领取 ============ */

    /**
     * 申请一次可领肥料的广告播放位。服务端会在回包里带当日频控标记，由调用方决定是否继续。
     */
    public static String openAdSlot() {
        JSONArray args = new JSONArray();
        JSONObject body = new JSONObject();
        try {
            body.put("spaceCode", "BABA_FARM_EXPAND_FEEDS");
            body.put("source", "staticLinkFeed");
            args.put(body);
        } catch (Exception ignored) {
        }
        return call(
                "com.alipay.adtask.biz.mobilegw.service.interaction.create", args.toString(), "");
    }

    /**
     * 结束一次广告播放位并结算肥料奖励。成功回包形如 {@code {"success":true,"errCode":"0"}}，不含 resultCode。
     */
    public static String settleAdSlot(String playBizId) {
        JSONArray args = new JSONArray();
        JSONObject body = new JSONObject();
        try {
            body.put("playBizId", playBizId == null ? "" : playBizId);
            body.put("source", "staticLinkFeed");
            args.put(body);
        } catch (Exception ignored) {
        }
        return call(
                "com.alipay.adtask.biz.mobilegw.service.interaction.finish", args.toString(), playBizId);
    }

    /**
     * 查询 feeds 广告播放位，拿播放凭证和事件奖励信息。
     */
    public static String fetchAdSlotInfo(String spaceCode, String session) {
        try {
            JSONObject pos = new JSONObject();
            pos.put("extMap", new JSONObject());
            pos.put("referInfo", new JSONObject());
            pos.put("searchInfo", new JSONObject());
            pos.put("spaceCode", spaceCode);

            JSONObject page = new JSONObject();
            page.put("adComponentType", "FEEDS");
            page.put("adComponentVersion", "4.28.66");
            page.put("enableFusion", true);
            page.put("networkType", "WIFI");
            page.put("pageFrom", "ch_url-https://render.alipay.com/p/yuyan/180020010001263018/game.html");
            page.put("pageNo", 1);
            page.put("pageUrl", "https://render.alipay.com/p/yuyan/180020010001256918/multi-stage-task.html"
                    + "?caprMode=sync&spaceCodeFeeds=" + spaceCode + "&usePlayLink=true");
            page.put("session", session);
            page.put("unionAppId", "2060090000304921");
            page.put("usePlayLink", "true");
            page.put("xlightRuntimeSDKversion", "4.28.66");
            page.put("xlightSDKType", "h5");
            page.put("xlightSDKVersion", "4.28.66");

            JSONObject req = new JSONObject();
            req.put("positionRequest", pos);
            req.put("sdkPageInfo", page);
            return call("com.alipay.adexchange.ad.facade.xlightPlugin",
                    new JSONArray().put(req).toString(), spaceCode);
        } catch (Exception ignored) {
            return "";
        }
    }

    /**
     * 结算 feeds 广告播放位，携带播放事件信息。
     * <p>{@code event} 必须是查询回包里 {@code eventRewardInfoList[0]} 原样回传，缺它服务端不认这次播放。
     */
    public static String settleAdSlotWithEvent(String playBizId, String taskSceneCode,
                                              String taskType, JSONObject event) {
        try {
            JSONObject ext = new JSONObject();
            ext.put("iepTaskSceneCode", taskSceneCode == null ? "" : taskSceneCode);
            ext.put("iepTaskType", taskType == null ? "" : taskType);

            JSONObject body = new JSONObject();
            body.put("extendInfo", ext);
            body.put("playBizId", playBizId == null ? "" : playBizId);
            if (event != null) {
                body.put("playEventInfo", event);
            }
            body.put("source", "staticLinkFeed");
            return call("com.alipay.adtask.biz.mobilegw.service.interaction.finish",
                    new JSONArray().put(body).toString(), playBizId);
        } catch (Exception ignored) {
            return "";
        }
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====
    public static String gamepreloadConsult(String a, String b) {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String submitDrawGameDuration(String a, int b, String c) {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String submitDrawGameEvent(String a, String b, long c, Object d) {
        return "";
    }

    /* ============ 互通美食 / 回访奖励 / 小队亲密度 / 兔子自产肥料 ============ */

    /** 新版本接口（互通美食、亲密度、兔子快照等）使用的版本号 */
    private static final String RPC_VERSION_NEW = "20260721.01";

    /** 回访奖励专用版本与入口标识（抓包原文 version=20261022.01、diversionSource=patch9Visit） */
    public static final String VISIT_AWARD_VERSION = "20261022.01";
    public static final String VISIT_AWARD_DIVERSION = "patch9Visit";
    public static final String VISIT_AWARD_SOURCE = "ch_appcenter__chsub_9patch";

    /** 互通美食联动任务查询：source 决定服务端是否下发 rightsSendTask */
    public static String orchardLazyIndexForCuisine() {
        return call("com.alipay.antorchard.orchardLazyIndex",
                "[{\"appMode\":\"normal\",\"canAddHome\":false,\"currentPlantScene\":\"main\","
                        + "\"diversionSource\":\"DEFAULT\",\"hasWaitExchange\":false,"
                        + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\","
                        + "\"source\":\"ZHUANGYUAN_QIPAO_GJSL\",\"version\":\"" + RPC_VERSION_NEW + "\"}]", "");
    }

    /** 互通美食任务专用施肥：单次、非批量，带设备指纹；与普通施肥的 source 区分开 */
    public static String spreadManureForCuisine(String wua) {
        String wuaField = (wua == null || wua.isEmpty()) ? "" : ",\"wua\":\"" + wua + "\"";
        return call("com.alipay.antfarm.orchardSpreadManure",
                "[{\"plantScene\":\"main\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\","
                        + "\"source\":\"ZHUANGYUAN_QIPAO_GJSL\",\"useBatchSpread\":false,"
                        + "\"version\":\"" + RPC_VERSION_NEW + "\"" + wuaField + "}]", "cuisine");
    }

    /** 回访奖励探测请求（canCollect/needManualReceive/manureCount），不带 manualReceive */
    public static String queryOrchardVisitAward() {
        String requestData = "[{\"diversionSource\":\"" + VISIT_AWARD_DIVERSION
                + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"" + VISIT_AWARD_SOURCE
                + "\",\"version\":\"" + VISIT_AWARD_VERSION + "\"}]";
        return call("com.alipay.antorchard.receiveOrchardVisitAward", requestData, "");
    }

    /** 回访奖励手动领取：仅当探测回包 canCollect=true 且 needManualReceive=true 时才发 */
    public static String receiveOrchardVisitAwardManual() {
        String requestData = "[{\"diversionSource\":\"" + VISIT_AWARD_DIVERSION + "\",\"manualReceive\":true,"
                + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"" + VISIT_AWARD_SOURCE
                + "\",\"version\":\"" + VISIT_AWARD_VERSION + "\"}]";
        return call("com.alipay.antorchard.receiveOrchardVisitAward", requestData, "");
    }

    /* ============ 合种队伍（普通合种 - 亲情树/家庭树） ============ */

    /** 合种队伍接口版本（2026-12-21 真机抓包/实测） */
    private static final String TEAM_VERSION = "20261211.01";
    private static final String TEAM_SOURCE = "ch_appcenter__chsub_9patch";

    public static String orchardListTeamType() {
        return call("com.alipay.antfarm.orchardListTeamType", "[{}]", "");
    }

    public static String orchardGetTeamInfo() {
        return call("com.alipay.antfarm.orchardGetTeamInfo",
                "[{\"orderByDay\":true,\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\","
                        + "\"showCount\":true,\"source\":\"" + TEAM_SOURCE + "\",\"version\":\"" + TEAM_VERSION + "\"}]", "");
    }

    public static String orchardCreateTeam(String teamName, String teamType) {
        String name = StringUtil.escapeJson(teamName == null ? "" : teamName);
        String type = StringUtil.escapeJson(teamType == null ? "family" : teamType);
        return call("com.alipay.antfarm.orchardCreateTeam",
                "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"" + TEAM_SOURCE + "\","
                        + "\"teamName\":\"" + name + "\",\"teamType\":\"" + type + "\",\"version\":\"" + TEAM_VERSION + "\"}]", teamType);
    }

    public static String orchardStartInvite() {
        return call("com.alipay.antfarm.orchardStartInvite",
                "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"" + TEAM_SOURCE + "\","
                        + "\"version\":\"" + TEAM_VERSION + "\"}]", "");
    }

    public static String orchardGetTeamInviteInfo(String inviteCode) {
        String code = StringUtil.escapeJson(inviteCode == null ? "" : inviteCode);
        return call("com.alipay.antfarm.orchardGetTeamInviteInfo",
                "[{\"inviteCode\":\"" + code + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\","
                        + "\"source\":\"teamShare\",\"version\":\"" + TEAM_VERSION + "\"}]", inviteCode);
    }

    public static String orchardJoinTeam(String inviteCode) {
        String code = StringUtil.escapeJson(inviteCode == null ? "" : inviteCode);
        return call("com.alipay.antfarm.orchardJoinTeam",
                "[{\"inviteCode\":\"" + code + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ORCHARD\","
                        + "\"source\":\"" + TEAM_SOURCE + "\",\"version\":\"" + TEAM_VERSION + "\"}]", inviteCode);
    }

    /* ============ 百县百品助农行动（参考 Sesame-Wao 抓包）============ */

    /** 助农查询/领奖接口固定来源标识，两个接口都要求原样回传 */
    public static final String AGRI_SOURCE = "ch_appcenter__chsub_commonapp";
    /** 助农活动接口版本号（2026-11 抓包值） */
    public static final String AGRI_VERSION = "20261022.01";

    /** 助农好农货连抽（一次 N 连，实测上限 5） */
    public static String batchDrawAgriGoods(String activityId, String sceneCode, int times) {
        String requestData = "[{\"activityId\":\"" + activityId + "\",\"requestType\":\"NORMAL\","
                + "\"sceneCode\":\"" + sceneCode + "\",\"source\":\"antorchard\","
                + "\"times\":" + times + ",\"version\":\"" + AGRI_VERSION + "\"}]";
        return call("com.alipay.antiepdrawprod.batchDrawantorchard", requestData, activityId);
    }


    /** 统一请求入口：先门控（熔断→同 key 上限→分类每日预算）再发请求，结果分级登记并按节拍等待。 */
    static String call(String api, String args, String detail) {
        return call(api, args, detail, 3, -1);
    }

    /** 单次尝试入口（不重试）：家庭任务与循环型调用点自己控制重试与间隔，避免长时间阻塞。 */
    static String callOnce(String api, String args, String detail) {
        return call(api, args, detail, 1, 0);
    }

    private static String call(String api, String args, String detail, int tryCount, int retryInterval) {
        String category = categoryOf(api, args);
        if (!OrchardRequestGate.allow(requestKey(api, detail), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, args, tryCount, retryInterval);
        } catch (Throwable t) {
            OrchardRequestGate.recordFailure();
            Log.record("芭芭农场 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            OrchardRequestGate.sleep();
            return "{}";
        }
        OrchardRequestGate.record(resp);
        OrchardRequestGate.sleep();
        return resp;
    }

    /**
     * 按接口路径归类到 {@code MemberActionBudget.CAT_ORCHARD_*}。
     *
     * <p>农场与庄园共用 {@code com.alipay.antfarm.*} / {@code com.alipay.antiep.*} 命名空间，
     * 同类接口（任务/领奖/完成）权限不同，必须按接口全名而非前缀判定；参数里的场景码仅用于
     * 区分助农/抽抽乐场景（{@code ORCHARD_GOODS_DRAW} / {@code ANTORCHARD_DRAW_TIMES}）。
     */
    static String categoryOf(String api, String args) {
        String name = api == null ? "" : api;
        String arg = args == null ? "" : args;
        String upper = arg.toUpperCase(Locale.ROOT);
        // 主页 / 进园 / 同步 / 种子列表 / 额外信息 / 首页 feeds 与投放位
        if (name.endsWith(".antfarm.orchardIndex")
                || name.endsWith(".antfarm.orchardSyncIndex")
                || name.endsWith(".antorchard.orchardSyncIndex")
                || name.endsWith(".antorchard.extraInfoGet")
                || name.endsWith(".antorchard.extraInfoSet")
                || name.endsWith(".antfarm.orchardSeedList")
                || name.endsWith(".antorchard.orchardLazyIndex")
                || name.endsWith(".antorchard.indexFeeds")
                || name.endsWith(".antorchard.orchardIndexDelivery")) {
            return MemberActionBudget.CAT_ORCHARD_HOME;
        }
        // 照料：施肥 / 除草 / 雇工 / 切换场景
        if (name.endsWith(".antfarm.orchardSpreadManure")
                || name.endsWith(".antorchard.mowGrassInfo")
                || name.endsWith(".antorchard.batchHireAnimalRecommend")
                || name.endsWith(".antorchard.batchHireAnimal")
                || name.endsWith(".antorchard.switchPlantScene")) {
            return MemberActionBudget.CAT_ORCHARD_CARE;
        }
        // 收获 / 种植 / 换种 / 肥料厂逐个收锅（一轮按锅数连发，不能落兜底小额分类）
        if (name.endsWith(".antfarm.orchardSelectSeed")
                || name.endsWith(".antfarm.collectManurePot")
                || name.startsWith("mtop.tmall.farm.commonapi.")) {
            return MemberActionBudget.CAT_ORCHARD_HARVEST;
        }
        // 任务：列表 / 申报 / 领奖 / 签到 / 任务肥料
        if (name.endsWith(".antfarm.orchardListTask")
                || name.endsWith(".antfarm.orchardDrawListTask")
                || name.endsWith(".antfarm.orchardSign")
                || name.endsWith(".antfarm.triggerTbTask")
                || name.endsWith(".antfarm.doFarmTask")
                || name.endsWith(".antiep.finishTask")
                || name.endsWith(".antiep.receiveTaskAward")
                || name.endsWith(".antieptask.receiveTaskAwardantorchard")
                || name.endsWith(".antieptask.listTaskantorchard")
                || name.endsWith(".antieptask.finishTaskantorchard")) {
            return MemberActionBudget.CAT_ORCHARD_TASK;
        }
        // 好友互助 / 合种队伍 / 小队亲密度 / 回访奖励
        if (name.endsWith(".antiep.achieveBeShareP2P")
                || name.endsWith(".antorchard.receiveOrchardVisitAward")
                || name.endsWith(".antfarm.orchardListTeamType")
                || name.endsWith(".antfarm.orchardGetTeamInfo")
                || name.endsWith(".antfarm.orchardCreateTeam")
                || name.endsWith(".antfarm.orchardStartInvite")
                || name.endsWith(".antfarm.orchardGetTeamInviteInfo")
                || name.endsWith(".antfarm.orchardJoinTeam")) {
            return MemberActionBudget.CAT_ORCHARD_FRIEND;
        }
        // 抽奖：抽抽乐 / 七日礼包 / 开宝箱 / 砸金蛋 / 助农刮卡
        if (name.endsWith(".antorchard.drawLottery")
                || name.endsWith(".antfarmlite.choosePrize")
                || name.endsWith(".antiepdrawprod.enterDrawActivityantorchard")
                || name.endsWith(".antiepdrawprod.drawantorchard")
                || name.endsWith(".antiepdrawprod.drawSyncantorchard")
                || name.endsWith(".antiepdrawprod.batchDrawantorchard")
                || name.endsWith(".antorchard.querySupportAgriActivity")
                || name.endsWith(".antorchard.claimSupportAgriReward")) {
            return MemberActionBudget.CAT_ORCHARD_DRAW;
        }
        // 活动：子地块 / 许愿 / 居民营地 / 限时挑战 / 余额宝
        if (name.endsWith(".antorchard.querySubplotsActivity")
                || name.endsWith(".antorchard.triggerSubplotsActivity")
                || name.endsWith(".antorchard.receiveOrchardRights")
                || name.endsWith(".yebbffweb.needle.yebHome.moneyTree.trigger")
                || name.endsWith(".yebPlantSceneRevenuePage")) {
            return MemberActionBudget.CAT_ORCHARD_ACTIVITY;
        }
        // 广告权益：扩展广告 / 施肥礼包广告 / 任务肥料上报
        if (name.startsWith("com.alipay.adtask.")
                || name.startsWith("com.alipay.adexchange.")) {
            return MemberActionBudget.CAT_ORCHARD_AD;
        }
        // 乐园与游戏：游戏中心 / 可选游戏 / 游戏时长 / 游戏事件
        if (name.endsWith(".antorchard.queryGameCenter")
                || name.endsWith(".antorchard.noticeGame")
                || name.endsWith(".antorchard.smashedGoldenEgg")
                || name.endsWith(".antorchard.queryOptionalPlay")
                || name.endsWith(".queryOptionalPlay")
                || name.startsWith("com.alipay.gamecenteruprod.")
                || name.startsWith("com.alipay.gameevent.")) {
            return MemberActionBudget.CAT_ORCHARD_GAME;
        }
        if (upper.isEmpty() && name.isEmpty()) {
            return MemberActionBudget.CAT_ORCHARD_OTHER;
        }
        return MemberActionBudget.CAT_ORCHARD_OTHER;
    }

    /** requestKey = 接口名 + 关键参数，用于同 key 单轮尝试上限。 */
    static String requestKey(String api, String detail) {
        String name = api == null ? "" : api;
        String d = detail == null ? "" : detail.trim();
        return d.isEmpty() ? name : name + "|" + d;
    }
}
