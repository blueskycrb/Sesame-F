package io.github.daqinshihuang.sesame.model.task.ancientTree;

import java.util.Locale;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 古树保护（ancientTree）统一 RPC 入口：首页概览、区县详情、项目详情、保护与兑换列表
 * 共 5 个接口全部经此门控。
 *
 * <p>固定顺序：门控(allow) → 发请求 → 登记结果(record) → 统一节拍(sleep)；异常同样登记失败并节拍。
 * 闸门拒绝返回 "{}"，调用方 {@code new JSONObject(...)} 后按 {@code checkResultCode} 空安全跳过。
 */
public class AncientTreeRpcCall {
    private static final String VERSION = "20230522";

    public static String homePage(String selectCityCode) {
        String data = "[{\"cityCode\":\"330100\",\"selectCityCode\":\"" + selectCityCode
                + "\",\"source\":\"antforesthome\"}]";
        return call("alipay.greenmatrix.rpc.h5.ancienttree.homePage", data);
    }

    public static String queryTreeItemsForExchange(String cityCode) {
        String data = "[{\"cityCode\":\"" + cityCode + "\",\"itemTypes\":\"\"," +
                "\"source\":\"chInfo_ch_appcenter__chsub_9patch\"," +
                "\"version\":\"" + VERSION + "\"}]";
        return call("alipay.antforest.forest.h5.queryTreeItemsForExchange", data);
    }

    public static String districtDetail(String districtCode) {
        String data = "[{\"districtCode\":\"" + districtCode + "\",\"source\":\"antforesthome\"}]";
        return call("alipay.greenmatrix.rpc.h5.ancienttree.districtDetail", data);
    }

    public static String projectDetail(String ancientTreeProjectId, String cityCode) {
        String data = "[{\"ancientTreeProjectId\":\"" + ancientTreeProjectId
                + "\",\"channel\":\"ONLINE\",\"cityCode\":\"" + cityCode + "\",\"source\":\"ancientreethome\"}]";
        return call("alipay.greenmatrix.rpc.h5.ancienttree.projectDetail", data);
    }

    public static String protect(String activityId, String ancientTreeProjectId, String cityCode) {
        String data = "[{\"ancientTreeActivityId\":\"" + activityId
                + "\",\"ancientTreeProjectId\":\"" + ancientTreeProjectId
                + "\",\"cityCode\":\"" + cityCode + "\",\"source\":\"ancientreethome\"}]";
        return call("alipay.greenmatrix.rpc.h5.ancienttree.protect", data);
    }

    /**
     * 统一请求入口：古树保护的全部 RPC（首页、区县、项目、保护、兑换列表）都经此门控。
     */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!AncientTreeRequestGate.allow(requestKey(api, data), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            AncientTreeRequestGate.recordFailure();
            Log.record("古树保护 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            AncientTreeRequestGate.sleep();
            return "{}";
        }
        AncientTreeRequestGate.record(resp);
        AncientTreeRequestGate.sleep();
        return resp;
    }

    /** 同 key 口径：接口路径 + 关键参数（从请求体提取 districtCode / projectId / cityCode 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体提取稳定标识，用于同一轮内区分不同区县 / 项目 / 城市，避免互相挤占同 key 上限。 */
    private static String detailOf(String data) {
        if (data == null || data.isEmpty()) {
            return "";
        }
        String[] keys = {"ancientTreeActivityId", "ancientTreeProjectId", "districtCode",
                "projectId", "selectCityCode", "cityCode"};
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

    /** 接口路径 → 古树保护分类（tree.*），按接口族归到 6 类预算。 */
    static String categoryOf(String api, String data) {
        String lower = api == null ? "" : api.trim().toLowerCase(Locale.ROOT);
        if (lower.endsWith(".homepage")) {
            return MemberActionBudget.CAT_TREE_HOME;
        }
        if (lower.endsWith(".districtdetail")) {
            return MemberActionBudget.CAT_TREE_DISTRICT;
        }
        if (lower.endsWith(".projectdetail")) {
            return MemberActionBudget.CAT_TREE_PROJECT;
        }
        if (lower.endsWith(".protect")) {
            return MemberActionBudget.CAT_TREE_PROTECT;
        }
        if (lower.endsWith(".querytreeitemsforexchange")) {
            return MemberActionBudget.CAT_TREE_EXCHANGE;
        }
        return MemberActionBudget.CAT_TREE_OTHER;
    }
}
