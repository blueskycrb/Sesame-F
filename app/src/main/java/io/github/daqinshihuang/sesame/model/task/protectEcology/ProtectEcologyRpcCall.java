package io.github.daqinshihuang.sesame.model.task.protectEcology;

import java.util.Locale;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 保护生态（protectEcology）统一 RPC 入口：{@link ProtectTreeRpcCall}、{@link CooperateRpcCall}、
 * {@link ProtectOceanRpcCall} 的 15 个接口全部经此门控。
 *
 * <p>固定顺序：门控(allow) → 发请求 → 登记结果(record) → 统一节拍(sleep)；异常同样登记失败并节拍。
 * 闸门拒绝返回 "{}"，调用方 {@code new JSONObject(...)} 后按 {@code checkResultCode} 空安全跳过。
 */
public class ProtectEcologyRpcCall {

    private ProtectEcologyRpcCall() {
    }

    /**
     * 统一请求入口：保护生态的全部 RPC（森林/保护地/护林员兑换、合种列表/详情/浇水/排行、
     * 碳中和、能量PK古树、保护海洋）都经此门控。
     */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!ProtectEcologyRequestGate.allow(requestKey(api, data), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            ProtectEcologyRequestGate.recordFailure();
            Log.record("生态保护 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            ProtectEcologyRequestGate.sleep();
            return "{}";
        }
        ProtectEcologyRequestGate.record(resp);
        ProtectEcologyRequestGate.sleep();
        return resp;
    }

    /** 同 key 口径：接口路径 + 关键参数（从请求体提取 projectId / cooperationId / activityId 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体提取稳定标识，用于同一轮内区分不同项目/合种/活动/海滩，避免互相挤占同 key 上限。 */
    private static String detailOf(String data) {
        if (data == null || data.isEmpty()) {
            return "";
        }
        String[] keys = {"projectId", "projectCode", "cooperationId", "activityId", "cultivationCode",
                "actionCode", "bizType", "userId"};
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

    /** 接口路径 + 活动 actionCode → 保护生态分类（protect.*），按接口族归到 10 类预算。 */
    static String categoryOf(String api, String data) {
        String lower = api == null ? "" : api.trim().toLowerCase(Locale.ROOT);
        String arg = data == null ? "" : data.toLowerCase(Locale.ROOT);
        // 合种浇水与排行
        if (lower.endsWith(".cooperatewater") || lower.endsWith(".querycooperaterank")) {
            return MemberActionBudget.CAT_PROTECT_COOPWATER;
        }
        // 合种列表与明细
        if (lower.endsWith(".queryusercooperateplantlist") || lower.endsWith(".querycooperateplant")) {
            return MemberActionBudget.CAT_PROTECT_COOP;
        }
        // 保护海洋：列表/详情与兑换分开计入
        if (lower.startsWith("alipay.antocean.ocean.h5.")) {
            if (lower.endsWith(".exchangetree")) {
                return MemberActionBudget.CAT_PROTECT_OCEANEX;
            }
            return MemberActionBudget.CAT_PROTECT_OCEAN;
        }
        // 能量PK古树：森林活动端点（queryTreeMap 等）
        if (lower.contains("alipay.antforest.forest.h5.activity.dorubickactivity")) {
            return MemberActionBudget.CAT_PROTECT_PK;
        }
        // 碳中和与 PK 关卡共用公益 rubick 端点：按 actionCode 区分（pkSeason2Home/Water 为 PK）
        if (lower.contains("charityactivity.rubick.rpc.h5.dorubickactivity")) {
            if (arg.contains("pkseason")) {
                return MemberActionBudget.CAT_PROTECT_PK;
            }
            return MemberActionBudget.CAT_PROTECT_CARBON;
        }
        // 森林/保护地/护林员兑换与动物点亮
        if (lower.endsWith(".exchangetree") || lower.endsWith(".applygoldanimalcert")) {
            return MemberActionBudget.CAT_PROTECT_EXCHANGE;
        }
        // 森林/保护地单项目详情查询
        if (lower.endsWith(".querytreeforexchange")) {
            return MemberActionBudget.CAT_PROTECT_TREE;
        }
        // 首页地图与可兑换项目/保护地列表
        if (lower.endsWith(".queryareatrees") || lower.endsWith(".querytreeitemsforexchange")) {
            return MemberActionBudget.CAT_PROTECT_HOME;
        }
        return MemberActionBudget.CAT_PROTECT_OTHER;
    }
}
