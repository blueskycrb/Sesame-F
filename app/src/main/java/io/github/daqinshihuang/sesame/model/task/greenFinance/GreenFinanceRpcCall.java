package io.github.daqinshihuang.sesame.model.task.greenFinance;

import java.util.Locale;

import org.json.JSONArray;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.model.common.rpcCall.BasePromoTaskRpcCall;
import io.github.daqinshihuang.sesame.util.StringUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 绿色经营Rpc请求类
 *
 * @author xiong
 */
public class GreenFinanceRpcCall extends BasePromoTaskRpcCall {

    /**
     * 绿色经营首页
     *
     * @return 结果
     */
    public static String greenFinanceIndex() {
        return call(
                "com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinancePageQueryService.indexV2",
                "[{\"clientVersion\":\"VERSION2\",\"custType\":\"MERCHANT\"}]");
    }

    /**
     * 批量收取
     *
     * @param bsnIds bsnIds
     * @return 结果
     */
    public static String batchSelfCollect(JSONArray bsnIds) {
        return call("com.alipay.mcaplatformunit.common.mobile.service.GreenFinancePointCollectService.batchSelfCollect",
                "[{\"bsnIds\":" + bsnIds + ",\"clientVersion\":\"VERSION2\",\"custType\":\"MERCHANT\",\"uid\":\""
                        + UserIdMap.getCurrentUid() + "\"}]");
    }

    /**
     * 签到查询
     *
     * @param sceneId sceneId
     * @return 结果
     */
    public static String signInQuery(String sceneId) {
        return call("com.alipay.loanpromoweb.promo.signin.query",
                "[{\"cycleCount\":7,\"cycleType\":\"d\",\"extInfo\":{},\"needContinuous\":1,\"sceneId\":\"" + StringUtil.escapeJson(sceneId) + "\"}]");
    }

    /**
     * 查询打卡记录
     *
     * @param firstBehaviorType 打卡类型
     * @return 结果
     */
    public static String queryUserTickItem(String firstBehaviorType) {
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceTickService.queryUserTickItem",
                "[{\"custType\":\"MERCHANT\",\"firstBehaviorType\":\"" + StringUtil.escapeJson(firstBehaviorType) + "\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }

    /**
     * 提交打卡
     *
     * @param firstBehaviorType 打卡类型
     * @param behaviorCode      记录编码
     * @return 结果
     */
    public static String submitTick(String firstBehaviorType, String behaviorCode) {
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceTickService.submitTick",
                "[{\"custType\":\"MERCHANT\",\"firstBehaviorType\":\"" + firstBehaviorType + "\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\",\"behaviorCode\":\"" + behaviorCode + "\"}]");
    }

    /**
     * 查询要过期了的金币
     *
     * @param day 多少天后
     * @return 结果
     */
    public static String queryExpireMcaPoint(long day) {
        return queryExpireMcaPointAt(System.currentTimeMillis() + day * 24 * 60 * 60 * 1000);
    }

    /**
     * 查询指定时间前到期的金币。
     *
     * @param expireDate 到期截止时刻（毫秒时间戳）
     */
    public static String queryExpireMcaPointAt(long expireDate) {
        //{"ariverRpcTraceId":"client`ZWBWO+Zb5kQDAHgksDyLs/tHP11O+Xc_283027","result":{"expirePoint":{"amount":"6762.00","amountInt":"6762","cent":"676200"}},"resultView":"处理成功","success":true}
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinancePageQueryService.queryExpireMcaPoint",
                "[{\"custType\":\"MERCHANT\",\"profitType\":\"MYBK_LOAN_DISCOUNT\",\"uid\":\"" + UserIdMap.getCurrentUid() +
                        "\",\"expireDate\":\"" + expireDate + "\"}]");
    }

    /**
     * 查询可捐助的项目、
     *
     * @return 结果
     */
    public static String queryAllDonationProjectNew() {
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceDonationService.queryAllDonationProjectNew",
                "[{\"custType\":\"MERCHANT\",\"subjectType\":\"ALL_DONATION\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }

    /**
     * 捐助
     *
     * @param projectId 项目id
     * @param amount    金额
     * @return 结果
     */
    public static String donation(String projectId, String amount) {
        //{"ariverRpcTraceId":"client`ZWBWO+Zb5kQDAHgksDyLs/tHP11fNHg_230398","result":{"amount":200,"bsnId":"202406231073250005003700277823650280","certificateId":"MBKO1043330320","custType":"MERCHANT","donateElectricityRatio":2,"donateTime":1719088281085,"gmtCreate":1652176865000,"gmtModify":32487667200000,"outBizNo":"1719088280762","projectId":"CLEAN_ENERGY_00001","projectName":"朝阳县光伏发电项目","showFlag":"Y","targetAmount":1162,"uid":"2088302146583284"},"resultView":"处理成功","success":true}
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceDonationService.donation",
                "[{\"custType\":\"MERCHANT\",\"donationGold\":\"" + amount + "\",\"uid\":\"" + UserIdMap.getCurrentUid() +
                        "\",\"outbizNo\":\"" + System.currentTimeMillis() + "\",\"projectId\":\"" + projectId + "\"}]");
    }

    /**
     * 查询评级任务列表
     *
     * @return 结果
     */
    public static String consultProveTaskList() {
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceProveTaskService.consultProveTaskList",
                "[{\"custType\":\"MERCHANT\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }

    /**
     * 查询绿色特权奖品
     *
     * @param campId campId
     * @return 结果
     */
    public static String queryPrizes(String campId) {
        return call("com.alipay.loanpromoweb.promo.camp.queryPrizes",
                "[{\"campIds\":[\"" + campId + "\"]}]");
    }

    /**
     * 绿色特权奖品领取
     *
     * @param campId campId
     * @return 结果
     */
    public static String campTrigger(String campId) {
        return call("com.alipay.loanpromoweb.promo.camp.trigger",
                "[{\"campId\":\"" + campId + "\"}]");
    }

    /**
     * 绿色评级
     *
     * @param bizType  类型ECO_FRIENDLY_BAG_PROVE、classifyTrashCanProve
     * @param imageUrl 图片路径
     * @return 结果
     */
    public static String proveTask(String bizType, String imageUrl) {
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceProveTaskService.proveTask",
                "[{\"bizType\":\"" + bizType + "\",\"custType\":\"MERCHANT\",\"imageUrl\":\"" + imageUrl +
                        "\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }

    /**
     * 绿色评级
     *
     * @param taskId 任务ID
     * @return 结果
     */
    public static String queryProveTaskStatus(String taskId) {
        return call("com.alipay.mcaplatformunit.common.mobile.newservice.GreenFinanceProveTaskService.queryProveTaskStatus",
                "[{\"taskId\":\"" + taskId + "\",\"custType\":\"MERCHANT\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }

    /**
     * 查询好友列表
     *
     * @return 结果
     */
    public static String queryRankingList(int startIndex) {
        return call("com.alipay.mcaplatformunit.common.mobile.service.GreenFinanceUserInteractionQueryService.queryRankingList",
                "[{\"clientVersion\":\"VERSION2\",\"custType\":\"MERCHANT\",\"includeMe\":true," +
                        "\"onlyRealFriend\":true,\"pageLimit\":10,\"rankingScene\":\"FRIEND\"," +
                        "\"rankingType\":\"OVERALL\",\"startIndex\":" + startIndex + ",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }

    /**
     * 查询一个可以收金币的好友
     *
     * @return 结果
     */
    public static String queryGuestIndexPoints(String guestId) {
        return call("com.alipay.mcaplatformunit.common.mobile.service.GreenFinanceUserInteractionQueryService.queryGuestIndexPoints",
                "[{\"clientVersion\":\"VERSION2\",\"custType\":\"MERCHANT\",\"guestCustType\":\"MERCHANT\",\"guestUid\":\"" +
                        guestId + "\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }

    public static String batchSteal(JSONArray bsnIds, String collectedUid) {
        return call("com.alipay.mcaplatformunit.common.mobile.service.GreenFinancePointCollectService.batchSteal",
                "[{\"bsnIds\":" + bsnIds + ",\"clientVersion\":\"VERSION2\",\"collectedCustType\":\"MERCHANT\"," +
                        "\"collectedUid\":\"" + collectedUid + "\",\"custType\":\"MERCHANT\",\"uid\":\"" + UserIdMap.getCurrentUid() + "\"}]");
    }


    /**
     * 统一请求入口：所有经营 RPC（本类 16 处、{@link io.github.daqinshihuang.sesame.model.common.rpcCall.BasePromoTaskRpcCall}
     * 的 taskQuery/taskTrigger/signInTrigger）都经此门控。
     * 固定顺序：门控(allow) → 发请求 → 登记结果(record) → 统一节拍(sleep)；异常同样登记失败并节拍。
     * 闸门拒绝返回 "{}"，经营调用方普遍直接 new JSONObject(resp) 并交 GreenFinanceResultPolicy 判定。
     */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!GreenFinanceRequestGate.allow(requestKey(api, data), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            GreenFinanceRequestGate.recordFailure();
            Log.record("绿色经营 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            GreenFinanceRequestGate.sleep();
            return "{}";
        }
        GreenFinanceRequestGate.record(resp);
        GreenFinanceRequestGate.sleep();
        return resp;
    }

    /** 同 key 口径：接口路径 + 关键参数（从请求体提取 appletId / taskId / sceneId / guestUid 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体提取稳定标识，用于同一轮内区分不同任务/场景/好友/项目，避免互相挤占同 key 上限。 */
    private static String detailOf(String data) {
        if (data == null || data.isEmpty()) {
            return "";
        }
        String[] keys = {"appletId", "taskId", "taskCenId", "sceneId", "campId", "projectId",
                "guestUid", "collectedUid", "firstBehaviorType", "behaviorCode", "startIndex"};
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

    /** 接口路径 → 经营分类（gf.*），按接口族归到 10 类预算。 */
    static String categoryOf(String api, String data) {
        String name = api == null ? "" : api.trim();
        String lower = name.toLowerCase(Locale.ROOT);
        if (lower.contains("greenfinancepagequeryservice.indexv2")) {
            return MemberActionBudget.CAT_GF_HOME;
        }
        if (lower.contains("greenfinancepointcollectservice.batchselfcollect")) {
            return MemberActionBudget.CAT_GF_COLLECT;
        }
        // 好友金币巡查与收取：排行榜分页 / 好友首页金币 / 批量收取
        if (lower.contains("greenfinanceuserinteractionqueryservice")
                || lower.contains("greenfinancepointcollectservice.batchsteal")) {
            return MemberActionBudget.CAT_GF_STEAL;
        }
        // 签到：查询与触发
        if (lower.contains("loanpromoweb.promo.signin.")) {
            return MemberActionBudget.CAT_GF_SIGN;
        }
        // 推广任务：任务查询与动作触发
        if (lower.contains("loanpromoweb.promo.task.")) {
            return MemberActionBudget.CAT_GF_TASK;
        }
        // 活动与评级奖品
        if (lower.contains("loanpromoweb.promo.camp.")) {
            return MemberActionBudget.CAT_GF_CAMP;
        }
        // 行为打卡：记录查询与提交
        if (lower.contains("greenfinancetickservice.")) {
            return MemberActionBudget.CAT_GF_TICK;
        }
        // 公益捐助：过期金币查询 / 项目列表 / 捐助
        if (lower.contains("greenfinancedonationservice.")
                || lower.contains("greenfinancepagequeryservice.queryexpiremcapoint")) {
            return MemberActionBudget.CAT_GF_DONATE;
        }
        // 绿色评级：任务列表 / 提交 / 状态
        if (lower.contains("greenfinanceprovetaskservice.")) {
            return MemberActionBudget.CAT_GF_PROVE;
        }
        return MemberActionBudget.CAT_GF_OTHER;
    }

}
