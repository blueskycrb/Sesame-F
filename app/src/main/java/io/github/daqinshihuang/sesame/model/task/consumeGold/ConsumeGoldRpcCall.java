/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.consumeGold;

import java.util.Locale;
import java.util.UUID;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.RandomUtil;

/**
 * 消费金（consumeGold）统一 RPC 入口：9 个请求方法（7 个接口）全部经此门控。
 *
 * <p>固定顺序：门控(allow) → 发请求 → 登记结果(record) → 统一节拍(sleep)；异常同样登记失败并节拍。
 * 闸门拒绝返回 "{}"，调用方 {@code new JSONObject(...)} 后按 success 空安全跳过。
 */
public class ConsumeGoldRpcCall {
    // private static final String VERSION = "20230522";

    private ConsumeGoldRpcCall() {
    }

    /**
     * 统一请求入口：任务列表/报名/提交/领奖、签到日历/开箱、首页、投币抽奖、广告回执全部经此门控。
     */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!ConsumeGoldRequestGate.allow(requestKey(api, data), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            ConsumeGoldRequestGate.recordFailure();
            Log.record("消费金 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            ConsumeGoldRequestGate.sleep();
            return "{}";
        }
        ConsumeGoldRequestGate.record(resp);
        ConsumeGoldRequestGate.sleep();
        return resp;
    }

    /** 同 key 口径：接口路径 + 关键参数（从请求体提取 taskSceneCode / taskId / outBizNo）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体提取稳定标识：任务场景、任务 ID、广告批次号，避免不同任务/场景互相挤占同 key 上限。 */
    private static String detailOf(String data) {
        if (data == null || data.isEmpty()) {
            return "";
        }
        String[] keys = {"taskSceneCode", "taskId", "outBizNo"};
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

    /** 接口路径（+ triggerAction）→ 消费金分类（cg.*），按接口族与触发动作归到 10 类预算。 */
    static String categoryOf(String api, String data) {
        String lower = api == null ? "" : api.trim().toLowerCase(Locale.ROOT);
        String arg = data == null ? "" : data.toLowerCase(Locale.ROOT);
        // 任务列表（先于首页 index 判断，避免后缀混淆）
        if (lower.endsWith(".taskv2.index")) {
            return MemberActionBudget.CAT_CG_TASK;
        }
        // 任务报名/提交/领奖共用 taskV2.trigger，按 triggerAction 分开计入
        if (lower.endsWith(".taskv2.trigger")) {
            if (arg.contains("\"triggeraction\":\"sign_up\"")) {
                return MemberActionBudget.CAT_CG_SIGNUP;
            }
            if (arg.contains("\"triggeraction\":\"send\"")) {
                return MemberActionBudget.CAT_CG_SEND;
            }
            if (arg.contains("\"triggeraction\":\"receive\"")) {
                return MemberActionBudget.CAT_CG_RECEIVE;
            }
            return MemberActionBudget.CAT_CG_OTHER;
        }
        // 签到日历与开箱
        if (lower.endsWith(".task.signin.calendar")) {
            return MemberActionBudget.CAT_CG_SIGN;
        }
        if (lower.endsWith(".task.openboxaward")) {
            return MemberActionBudget.CAT_CG_BOX;
        }
        // 投币抽奖
        if (lower.endsWith(".index.promo.trigger")) {
            return MemberActionBudget.CAT_CG_PROMO;
        }
        // 广告回执
        if (lower.endsWith(".send.promo.advertisement")) {
            return MemberActionBudget.CAT_CG_ADS;
        }
        // 消费金首页
        if (lower.endsWith(".consume.gold.index")) {
            return MemberActionBudget.CAT_CG_INDEX;
        }
        return MemberActionBudget.CAT_CG_OTHER;
    }

    public static String taskV2Index(String taskSceneCode) {
        return call("alipay.mobile.ipsponsorprod.consume.gold.taskV2.index",
                "[{\"alipayAppVersion\":\"10.5.36.8100\",\"appClient\":\"Android\",\"appSource\":\"consumeGold\",\"cacheMap\":{},\"clientTraceId\":\""
                        + UUID.randomUUID().toString()
                        + "\",\"clientVersion\":\"6.3.0\",\"favoriteStatus\":\"LowVersion\",\"taskSceneCode\":\""
                        + taskSceneCode + "\",\"userType\":\"new\"}]");
    }

    public static String consumeGoldIndex() {
        return call("alipay.mobile.ipsponsorprod.consume.gold.index",
                "[{\"appSource\":\"consumeGold\",\"cacheMap\":{},\"clientTraceId\":\""
                        + UUID.randomUUID().toString()
                        + "\",\"clientVersion\":\"6.3.0\",\"favoriteStatus\":\"LowVersion\"}]");
    }

    public static String signinCalendar() {
        return call("alipay.mobile.ipsponsorprod.consume.gold.task.signin.calendar",
                "[{}]");
    }

    public static String openBoxAward() {
        return call("alipay.mobile.ipsponsorprod.consume.gold.task.openBoxAward",
                "[{\"actionAwardDetails\":[{\"actionType\":\"date_sign_start\"}],\"bizType\":\"CONSUME_GOLD\",\"boxType\":\"CONSUME_GOLD_SIGN_DATE\",\"clientVersion\":\"6.3.0\",\"timeScaleType\":0,\"userType\":\"new\"}]");
    }

    public static String taskV2TriggerSignUp(String taskId) {
        return call("alipay.mobile.ipsponsorprod.consume.gold.taskV2.trigger",
                "[{\"taskId\":\"" + taskId + "\",\"triggerAction\":\"SIGN_UP\"}]");
    }

    public static String taskV2TriggerSend(String taskId) {
        return call("alipay.mobile.ipsponsorprod.consume.gold.taskV2.trigger",
                "[{\"taskId\":\"" + taskId + "\",\"triggerAction\":\"SEND\"}]");
    }

    public static String taskV2TriggerReceive(String taskId) {
        return call("alipay.mobile.ipsponsorprod.consume.gold.taskV2.trigger",
                "[{\"taskId\":\"" + taskId + "\",\"triggerAction\":\"RECEIVE\"}]");
    }

    public static String promoTrigger() {
        return call("alipay.mobile.ipsponsorprod.consume.gold.index.promo.trigger",
                "[{\"appSource\":\"consumeGold\",\"cacheMap\":{},\"clientTraceId\":\""
                        + UUID.randomUUID().toString()
                        + "\",\"clientVersion\":\"6.3.0\",\"favoriteStatus\":\"UnFavorite\",\"requestId\":\""
                        + RandomUtil.shortUuid().toUpperCase() + "\"}]");
    }

    public static String advertisement(String outBizNo) {
        return call("alipay.mobile.ipsponsorprod.consume.gold.send.promo.advertisement",
                "[{\"appSource\":\"consumeGold\",\"cacheMap\":{},\"clientTraceId\":\""
                        + UUID.randomUUID().toString()
                        + "\",\"clientVersion\":\"6.3.0\",\"favoriteStatus\":\"UnFavorite\",\"outBizNo\":\""
                        + outBizNo
                        + "\",\"type\":\"HOME_PROMO_ADVERTISEMENT\",\"userType\":\"new\"}]");
    }
}
