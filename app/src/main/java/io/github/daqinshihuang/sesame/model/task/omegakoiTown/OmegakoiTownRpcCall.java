/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Sesame-GR (Dragon813)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.omegakoiTown;

import java.util.Locale;
import java.util.UUID;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.RandomUtil;

/**
 * 小镇（omegakoiTown）统一 RPC 入口：20 个接口全部经此门控。
 *
 * <p>固定顺序：门控(allow) → 发请求 → 登记结果(record) → 统一节拍(sleep)；异常同样登记失败并节拍。
 * 闸门拒绝返回 "{}"，调用方 {@code new JSONObject(...)} 后按 success 空安全跳过。
 */
public class OmegakoiTownRpcCall {
    private static final String version = "2.0";

    private OmegakoiTownRpcCall() {
    }

    /**
     * 统一请求入口：任务列表/领奖、签到、房屋产品/收金、建造/买地、场景任务、气球、用户信息、
     * 人群匹配、配置查询全部经此门控。
     */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!OmegakoiTownRequestGate.allow(requestKey(api, data), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            OmegakoiTownRequestGate.recordFailure();
            Log.record("小镇 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            OmegakoiTownRequestGate.sleep();
            return "{}";
        }
        OmegakoiTownRequestGate.record(resp);
        OmegakoiTownRequestGate.sleep();
        return resp;
    }

    /** 同 key 口径：接口路径 + 关键参数（从请求体提取 houseId / taskId / groundId / questId 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体提取稳定标识，用于同一轮内区分不同房屋/任务/地块/场景，避免互相挤占同 key 上限。 */
    private static String detailOf(String data) {
        if (data == null || data.isEmpty()) {
            return "";
        }
        String[] keys = {"houseId", "taskId", "groundId", "questId", "scenarioId", "id"};
        for (String k : keys) {
            String v = extractValue(data, k);
            if (!v.isEmpty()) {
                return k + "=" + v;
            }
        }
        return "";
    }

    private static String extractValue(String data, String key) {
        String pat = "\"" + key + "\"";
        int i = data.indexOf(pat);
        if (i < 0) {
            return "";
        }
        i += pat.length();
        while (i < data.length() && Character.isWhitespace(data.charAt(i))) {
            i++;
        }
        if (i >= data.length() || data.charAt(i) != ':') {
            return "";
        }
        i++;
        while (i < data.length() && Character.isWhitespace(data.charAt(i))) {
            i++;
        }
        if (i >= data.length()) {
            return "";
        }
        char c = data.charAt(i);
        if (c == '"') {
            int end = data.indexOf('"', i + 1);
            return end > i + 1 ? data.substring(i + 1, end) : "";
        }
        int j = i;
        while (j < data.length() && (Character.isDigit(data.charAt(j)) || data.charAt(j) == '-' || data.charAt(j) == '.')) {
            j++;
        }
        return j > i ? data.substring(i, j) : "";
    }

    /** 接口路径 → 小镇分类（town.*），按接口族归到 10 类预算。 */
    static String categoryOf(String api, String data) {
        String lower = api == null ? "" : api.trim().toLowerCase(Locale.ROOT);
        // 任务列表与领奖
        if (lower.endsWith(".task.getusertasks") || lower.endsWith(".task.triggertaskreward")) {
            return MemberActionBudget.CAT_TOWN_TASK;
        }
        // 签到状态与签到
        if (lower.endsWith(".signin.getsigninstatus") || lower.endsWith(".signin.signin")) {
            return MemberActionBudget.CAT_TOWN_SIGN;
        }
        // 收金与气球收集
        if (lower.endsWith(".house.collect") || lower.endsWith(".balloon.getballoonsreadytocollect")
                || lower.endsWith(".balloon.getcurrentballoonsbytarget")) {
            return MemberActionBudget.CAT_TOWN_COLLECT;
        }
        // 建造与地块购买
        if (lower.endsWith(".house.build") || lower.endsWith(".ground.buy")) {
            return MemberActionBudget.CAT_TOWN_BUILD;
        }
        // 场景任务查询与完成
        if (lower.endsWith(".scenario.getuserquests") || lower.endsWith(".scenario.completequest")) {
            return MemberActionBudget.CAT_TOWN_QUEST;
        }
        // 用户分数、分享与凤蝶数据
        if (lower.endsWith(".user.getuserscore") || lower.endsWith(".user.getshareid")
                || lower.endsWith(".user.getfengdiedata")) {
            return MemberActionBudget.CAT_TOWN_USER;
        }
        // 人群匹配
        if (lower.endsWith(".common.user.matchcrowd")) {
            return MemberActionBudget.CAT_TOWN_CROWD;
        }
        // 应用配置查询
        if (lower.equals("alipay.mappconfig.queryappinfo")) {
            return MemberActionBudget.CAT_TOWN_CONFIG;
        }
        // 首页概览：房屋产品、我的房屋、我的地块、商店商品
        if (lower.endsWith(".house.product") || lower.endsWith(".house.getuserhouses")
                || lower.endsWith(".ground.getusergrounds") || lower.endsWith(".shop.getproduct")) {
            return MemberActionBudget.CAT_TOWN_HOME;
        }
        return MemberActionBudget.CAT_TOWN_OTHER;
    }

    public static String houseProduct() {
        return call("com.alipay.omegakoi.town.v2.house.product",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\",\"shouldScoreReward\":true}]");
    }

    public static String houseBuild(String groundId, String houseId) {
        return call("com.alipay.omegakoi.town.v2.house.build",
                "[{\"groundId\":\"" + groundId + "\",\"houseId\":\"" + houseId
                        + "\",\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getUserScore() {
        return call("com.alipay.omegakoi.town.v2.user.getUserScore",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getBalloonsReadyToCollect() {
        return call("com.alipay.omegakoi.town.v2.balloon.getBalloonsReadyToCollect",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getUserQuests() {
        return call("com.alipay.omegakoi.town.v2.scenario.getUserQuests",
                "[{\"disableQuests\":true,\"outBizNo\":\"" + UUID.randomUUID().toString()
                        + "\",\"scenarioId\":\"shopNewestTips\"}]");
    }

    public static String completeQuest(String questId, String scenarioId) {
        return call("com.alipay.omegakoi.town.v2.scenario.completeQuest",
                "[{\"optionIndex\":0,\"outBizNo\":\"" + UUID.randomUUID().toString() + "\",\"questId\":\"" + questId
                        + "\",\"scenarioId\":\"" + scenarioId + "\",\"showType\":\"mayor\"}]");
    }

    public static String groundBuy(String groundId) {
        return call("com.alipay.omegakoi.town.v2.ground.buy",
                "[{\"groundId\":\"" + groundId + "\",\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getCurrentBalloonsByTarget(String groundId) {
        return call("com.alipay.omegakoi.town.v2.balloon.getCurrentBalloonsByTarget",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getUserTasks() {
        return call("com.alipay.omegakoi.town.v2.task.getUserTasks",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String queryAppInfo(String app_id) {
        return call("alipay.mappconfig.queryAppInfo",
                "[{\"baseInfoReq\":{\"appIds\":[\"" + app_id
                        + "\"],\"platform\":\"ANDROID\",\"pre\":false,\"width\":0},\"packInfoReq\":{\"bundleid\":\"com.alipay.alipaywallet\",\"channel\":\"offical\",\"client\":\"10.5.36.8100\",\"env\":\"production\",\"platform\":\"android\",\"protocol\":\"1.0\",\"query\":\"{\\\""
                        + app_id + "\\\":{\\\"app_id\\\":\\\"" + app_id
                        + "\\\",\\\"version\\\":\\\"*\\\",\\\"isTarget\\\":\\\"YES\\\"}}\",\"reqmode\":\"async\",\"sdk\":\"1.3.0.0\",\"system\":\"10\"},\"reqType\":2}]");
    }

    public static String triggerTaskReward(String taskId) {
        return call("com.alipay.omegakoi.town.v2.task.triggerTaskReward",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\",\"taskId\":\"" + taskId + "\"}]");
    }

    public static String getShareId() {
        return call("com.alipay.omegakoi.town.v2.user.getShareId",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getFengdieData() {
        return call("com.alipay.omegakoi.town.v2.user.getFengdieData",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getSignInStatus() {
        return call("com.alipay.omegakoi.town.v2.signIn.getSignInStatus",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String signIn() {
        return call("com.alipay.omegakoi.town.v2.signIn.signIn",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getProduct() {
        return call("com.alipay.omegakoi.town.v2.shop.getProduct",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getUserGrounds() {
        return call("com.alipay.omegakoi.town.v2.ground.getUserGrounds",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String getUserHouses() {
        return call("com.alipay.omegakoi.town.v2.house.getUserHouses",
                "[{\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String collect(String houseId, long id) {
        return call("com.alipay.omegakoi.town.v2.house.collect",
                "[{\"houseId\":\"" + houseId + "\",\"id\":" + id
                        + ",\"outBizNo\":\"" + UUID.randomUUID().toString() + "\"}]");
    }

    public static String matchCrowd() {
        return call("com.alipay.omegakoi.common.user.matchCrowd",
                "[{\"crowdCodes\":[\"OUW7WQPH7\",\"OM9K933XZ\"],\"outBizNo\":\"60123460-b6ac-11ee-95b2-3be423343437\"}]");
    }
}
