package io.github.daqinshihuang.sesame.model.task.antOrchard;

import java.util.UUID;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.model.task.goldenbeans.GoldenBeansRequestGate;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 支付宝-金豆夺宝（芭芭农场下的新玩法）RPC 封装
 * <p>
 * 接口命名空间 com.alipay.goldenbean.*，source 固定为 babafarm。
 * 接口版本随支付宝更新可能变化。
 */
public class GoldenBeanRpcCall {

    // 固定的版本号与来源（VERSION/SOURCE 供 doFarmTask 伪申报与 M 项目传参保持一致）
    public static final String VERSION = "20260803.01";
    /**
     * 任务列表专用的接口版本。
     * 20260803.01 的服务端响应只回 18 条任务、不含「从支付宝首页访问金豆」
     * （GOLDEN_BEAN_TASK_CHANGYONGFANGWEN）；用 20261106.01 才回 19 条并带上该任务。
     * 2026-11-20 真机对比：同为 source=babafarm、bizType=MASTER，旧版本 hasCHANGYONG=false。
     */
    public static final String VERSION_INDEX = "20261106.01";
    public static final String SOURCE = "babafarm";
    private static final String BIZ_TYPE = "MASTER";

    // 芝麻炼金入口参数（从炼金页进入金豆夺宝）
    public static final String BIZ_TYPE_ZHIMA = "ZHIMA";
    public static final String SOURCE_ZHIMA = "lianjin";
    public static final String VERSION_ZHIMA = "20260901.01";

    /**
     * 金豆夺宝首页数据
     * 返回 signInfo（签到）/manureExchangeInfo（肥料换豆）/taskList（任务）/jarInfo（罐子进度）等
     */
    public static String index() {
        return index(BIZ_TYPE, SOURCE, VERSION_INDEX);
    }

    /**
     * 金豆夺宝首页数据（指定入口）
     *
     * @param bizType MASTER=芭芭农场入口 / ZHIMA=芝麻炼金入口
     * @param source  babafarm=农场 / lianjin=炼金
     */
    public static String index(String bizType, String source, String version) {
        return call("com.alipay.goldenbean.index", "[{\"bizType\":\"" + bizType + "\",\"darwinSceneList\":[\"indexLayoutTwo\",\"indexPreRequestCacheAB\",\"taskFlowHandGuide\"],\"source\":\"" + source + "\",\"version\":\"" + version + "\"}]", "com.alipay.goldenbean.index", MemberActionBudget.CAT_GB_HOME);
    }

    /**
     * 每日签到领金豆
     *
     * @param signKey 当日签到 key，取自 index 响应 signInfo.currentSignKey（形如 2026-08-18）
     */
    public static String sign(String signKey) {
        return sign(BIZ_TYPE, SOURCE, VERSION, signKey);
    }

    /**
     * 每日签到领金豆（指定入口）
     */
    public static String sign(String bizType, String source, String version, String signKey) {
        return call("com.alipay.goldenbean.sign", "[{\"bizType\":\"" + bizType + "\",\"signKey\":\"" + signKey + "\",\"source\":\"" + source + "\",\"version\":\"" + version + "\"}]", "com.alipay.goldenbean.sign", MemberActionBudget.CAT_GB_SIGN);
    }

    /**
     * 数据刷新（按需刷新首页各板块）
     *
     * @param syncTypeList 例如 JAR_INFO,SIGN,TASK_LIST,EXCHANGE_MANURE 等，以逗号分隔的裸值
     */
    public static String sync(String syncTypeList) {
        return sync(BIZ_TYPE, SOURCE, VERSION, syncTypeList);
    }

    /**
     * 数据刷新（指定入口）
     */
    public static String sync(String bizType, String source, String version, String syncTypeList) {
        return call("com.alipay.goldenbean.sync", "[{\"bizType\":\"" + bizType + "\",\"source\":\"" + source + "\",\"syncTypeList\":[" + syncTypeList + "],\"version\":\"" + version + "\"}]", "com.alipay.goldenbean.sync", MemberActionBudget.CAT_GB_HOME);
    }

    /**
     * 肥料换金豆（1肥料=1金豆，每日上限10w，最低800）
     *
     * @param exchangeBeanAmount 本次要兑换的金豆数量（等于消耗的肥料数量）
     */
    public static String manureExchange(int exchangeBeanAmount) {
        return manureExchange(BIZ_TYPE, SOURCE, VERSION, exchangeBeanAmount);
    }

    /**
     * 芝麻粒换金豆（指定入口；炼金入口1芝麻=beanReward金豆，每日上限1w金豆，最低80金豆）
     *
     * @param exchangeBeanAmount 本次要兑换的金豆数量（服务端按 beanReward 折算消耗芝麻粒）
     */
    public static String manureExchange(String bizType, String source, String version, int exchangeBeanAmount) {
        return call("com.alipay.goldenbean.manureExchange", "[{\"bizType\":\"" + bizType + "\",\"exchangeBeanAmount\":" + exchangeBeanAmount + ",\"source\":\"" + source + "\",\"version\":\"" + version + "\"}]", "com.alipay.goldenbean.manureExchange", MemberActionBudget.CAT_GB_EXCHANGE);
    }

    /**
     * 金猫矿工挖矿首页（读取棋盘、剩余下钩次数）
     */
    public static String minerIndex() {
        return call("com.alipay.goldenbean.miner.index", "[{\"bizType\":\"" + BIZ_TYPE + "\",\"source\":\"ch_url-https://render.alipay.com/p/yuyan/180020010001291350/index.html\",\"version\":\"" + VERSION + "\"}]", "com.alipay.goldenbean.miner.index", MemberActionBudget.CAT_GB_MINER);
    }

    /**
     * 触发类任务（挖矿/逛乐园/弹窗奖励等）
     *
     * @param taskId      任务 id
     * @param triggerType 触发类型，如 MARKETING_POPUP_CLICKED
     */
    public static String trigger(String taskId, String triggerType) {
        return call("com.alipay.goldenbean.trigger", "[{\"bizType\":\"" + BIZ_TYPE + "\",\"source\":\"" + SOURCE + "\",\"taskId\":\"" + taskId + "\",\"triggerType\":\"" + triggerType + "\",\"version\":\"" + VERSION + "\"}]", "com.alipay.goldenbean.trigger", MemberActionBudget.CAT_GB_TASK);
    }

    /**
     * 用App首页入口source重访金豆主页(触发"常用来访"任务, 服务端在访问瞬间自动发奖, 响应含receptionAwardCount)
     */
    public static String indexFromHome() {
        return call("com.alipay.goldenbean.index", "[{\"bizType\":\"" + BIZ_TYPE + "\",\"source\":\"ch_appcenter__chsub_commonapp\",\"version\":\"" + VERSION_INDEX + "\"}]", "com.alipay.goldenbean.index", MemberActionBudget.CAT_GB_HOME);
    }

    /**
     * 收取浮动金豆
     * @param assetId 浮动豆assetId(取自sync响应floatingBeans[].assetId)
     */
    public static String collect(String assetId) {
        return call("com.alipay.goldenbean.collect", "[{\"assetIds\":[\"" + assetId + "\"],\"bizType\":\"" + BIZ_TYPE + "\",\"source\":\"" + SOURCE + "\",\"version\":\"" + VERSION + "\"}]", "com.alipay.goldenbean.collect", MemberActionBudget.CAT_GB_HOME);
    }

    /**
     * 每日求签夺宝（得金豆），taskId 固定 FORTUNE_DRAW
     */
    public static String fortuneDraw() {
        return call("com.alipay.goldenbean.fortuneDraw", "[{\"bizType\":\"" + BIZ_TYPE + "\",\"source\":\"" + SOURCE + "\",\"taskId\":\"FORTUNE_DRAW\",\"version\":\"" + VERSION + "\"}]", "com.alipay.goldenbean.fortuneDraw", MemberActionBudget.CAT_GB_GAME);
    }

    /**
     * 金猫矿工下钩抓取一个物品
     *
     * @param grabResult 抓取结果类型，通常为 BEAN
     * @param itemId     要抓取的物品 id（取自 miner.index / 上一次 grab 响应的 currentLevel.items）
     */
    public static String minerGrab(String grabResult, String itemId) {
        String grabId = UUID.randomUUID().toString();
        return call("com.alipay.goldenbean.miner.grab", "[{\"bizType\":\"" + BIZ_TYPE + "\",\"grabId\":\"" + grabId + "\",\"grabResult\":\"" + grabResult + "\",\"itemId\":\"" + itemId + "\",\"source\":\"ch_url-https://render.alipay.com/p/yuyan/180020010001291350/index.html\",\"version\":\"" + VERSION + "\"}]", "com.alipay.goldenbean.miner.grab", MemberActionBudget.CAT_GB_MINER);
    }

    /**
     * 完成金豆夺宝任务（scene 固定 GOLDEN_BEAN_MASTER_TASK）
     *
     * @param taskType 任务类型，取自 taskList 的 spmExtend.iepTaskTracer（通常等于 taskId）
     */
    public static String finishTask(String sceneCode, String taskType) {
        return finishTask(BIZ_TYPE, SOURCE, VERSION, sceneCode, taskType);
    }

    /**
     * 完成金豆夺宝任务（指定入口；炼金入口 scene 为 GOLDEN_BEAN_ZHIMA_LIST）
     *
     * @param taskType 任务类型，取自 taskList 的 taskId
     */
    public static String finishTask(String bizType, String source, String version, String sceneCode, String taskType) {
        String userId = UserIdMap.getCurrentUid();
        String outBizNo = userId + System.currentTimeMillis();
        return call("com.alipay.antieptask.finishTaskantorchard", "[{\"bizType\":\"" + bizType + "\",\"finishBusinessInfo\":{\"bizType\":\"" + bizType + "\"},\"outBizNo\":\"" + outBizNo + "\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"" + source + "\",\"taskType\":\"" + taskType + "\",\"version\":\"" + version + "\"}]", "com.alipay.antieptask.finishTaskantorchard", MemberActionBudget.CAT_GB_TASK);
    }

    /**
     * 领取金豆夺宝任务奖励
     *
     * @param taskType 任务类型
     */
    public static String receiveTaskAward(String sceneCode, String taskType) {
        return receiveTaskAward(BIZ_TYPE, SOURCE, VERSION, sceneCode, taskType);
    }

    /**
     * 领取金豆夺宝任务奖励（指定入口）
     *
     * @param taskType 任务类型
     */
    public static String receiveTaskAward(String bizType, String source, String version, String sceneCode, String taskType) {
        return call("com.alipay.antieptask.receiveTaskAwardantorchard", "[{\"bizInfo\":{\"bizType\":\"" + bizType + "\"},\"bizType\":\"" + bizType + "\",\"ignoreLimit\":true,\"sceneCode\":\"" + sceneCode + "\",\"source\":\"" + source + "\",\"taskType\":\"" + taskType + "\",\"version\":\"" + version + "\"}]", "com.alipay.antieptask.receiveTaskAwardantorchard", MemberActionBudget.CAT_GB_TASK);
    }

    /**
     * 金豆乐园游戏列表（含 gameCenterDrawRights：usedQuota/quotaLimit/quotaCanUse），用于读取今日已得砸蛋机会
     */
    public static String queryGameCenterList() {
        return call("com.alipay.charitygamecenter.queryGameList", "[{\"bizType\":\"GOLDENBEAN\",\"commonDegradeFilterRequest\":{\"deviceLevel\":\"high\",\"platform\":\"Android\",\"unityDeviceLevel\":\"high\"},\"recentAppRecordList\":[]," + "\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"GOLDENBEAN\"," + "\"source\":\"H5\"," + "\"version\":\"" + VERSION + "\"" + "}]", "com.alipay.charitygamecenter.queryGameList", MemberActionBudget.CAT_GB_GAME);
    }
    /**
     * 金豆乐园砸蛋领奖（把攒到的砸蛋机会换成金豆）
     *
     * @param batchDrawCount 本次砸蛋次数，通常 1
     */
    public static String drawGameCenterAward(int batchDrawCount) {
        return call("com.alipay.charitygamecenter.drawGameCenterAward", "[{\"batchDrawCount\":" + batchDrawCount + ",\"bizType\":\"GOLDENBEAN\",\"requestType\":\"RPC\",\"sceneCode\":\"GOLDENBEAN\",\"source\":\"" + SOURCE + "\",\"version\":\"" + VERSION + "\"}]", "com.alipay.charitygamecenter.drawGameCenterAward", MemberActionBudget.CAT_GB_GAME);
    }

    /**
     * 统一请求入口：金豆夺宝的请求此前只有固定节奏，没有每日上限与熔断，
     * 服务端回次数上限/风控后仍会按原节奏空打。这里统一走金豆闸门，
     * 未通过（预算/节拍/同 key/熔断）直接返回空对象，调用方按失败分支处理。
     */
    private static String call(String api, String body, String key, String category) {
        if (!GoldenBeansRequestGate.allow(key, category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, body);
        } catch (Throwable t) {
            GoldenBeansRequestGate.recordFailure();
            GoldenBeansRequestGate.sleep();
            return "{}";
        }
        if (resp == null || resp.trim().isEmpty()) {
            GoldenBeansRequestGate.recordFailure();
        } else {
            GoldenBeansRequestGate.record(resp);
        }
        GoldenBeansRequestGate.sleep();
        return resp;
    }
}
