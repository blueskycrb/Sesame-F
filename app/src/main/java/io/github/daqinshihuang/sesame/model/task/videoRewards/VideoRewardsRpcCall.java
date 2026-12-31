/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.videoRewards;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 视频红包 RPC 调用（统一请求入口）。
 * 全部请求先经 {@link VideoRewardsRequestGate#allow(String, String)} 门控，再发请求，
 * 响应登记分级并走统一节拍；闸门拒绝返回空串。
 */
public final class VideoRewardsRpcCall {

    private static final String TAG = "VideoRewardsRpcCall";
    private static final String API_WALLET = "alipay.content.interact.task.wallet.v2";
    private static final String API_RESERVE = "alipay.content.interact.task.reserve";

    private VideoRewardsRpcCall() {
    }

    public static String queryWallet() {
        return queryWalletPage(1, 10);
    }

    /** 分页查询钱包：仍是同一个 wallet.v2 接口，仅改变分页参数，统一走门控与节拍。 */
    public static String queryWalletPage(int pageIndex, int pageSize) {
        return call(API_WALLET, "[{\"pageIndex\":" + pageIndex + ",\"pageSize\":" + pageSize + ",\"walletTab\":\"available\"}]");
    }

    public static String reserve() {
        return call(API_RESERVE, "[{\"sourcePage\":\"\",\"taskType\":\"reserve\"}]");
    }

    /** 统一调用：门控 → 发请求 → 登记结果 → 节拍；拒绝或异常返回空串。 */
    static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!VideoRewardsRequestGate.allow(requestKey(api, data), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data, 1, -1);
        } catch (Throwable t) {
            VideoRewardsRequestGate.recordFailure();
            Log.i(TAG, "视频红包请求异常[" + api + "]：" + t.getClass().getSimpleName());
            VideoRewardsRequestGate.sleep();
            return "";
        }
        VideoRewardsRequestGate.record(resp);
        VideoRewardsRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 接口路径 → 视频红包每日预算分类。 */
    static String categoryOf(String api, String data) {
        String a = api == null ? "" : api.trim();
        if (a.contains("wallet.v2")) {
            return MemberActionBudget.CAT_VR_WALLET;
        }
        if (a.contains("task.reserve")) {
            return MemberActionBudget.CAT_VR_RESERVE;
        }
        return MemberActionBudget.CAT_VR_OTHER;
    }

    /** 同 key 去重键：接口路径 + 关键参数（walletTab / taskType 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体（JSON 数组首项或 JSON 对象）提取关键参数，取不到返回空串。 */
    static String detailOf(String data) {
        if (data == null) {
            return "";
        }
        String t = data.trim();
        if (t.isEmpty()) {
            return "";
        }
        try {
            JSONObject jo = null;
            if (t.startsWith("[")) {
                JSONArray arr = new JSONArray(t);
                jo = arr.length() > 0 ? arr.optJSONObject(0) : null;
            } else if (t.startsWith("{")) {
                jo = new JSONObject(t);
            }
            if (jo == null) {
                return "";
            }
            for (String key : new String[]{"walletTab", "taskType", "taskId", "pageIndex"}) {
                String value = jo.optString(key, "");
                if (!value.isEmpty()) {
                    return key + "=" + value;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    /**
     * 领取视频红包钱包中可领取的红包（taskType=wallet）。
     */
    public static String claimReward(String rewardParams, String taskActivityId, String taskType) {
        try {
            org.json.JSONObject body = new org.json.JSONObject();
            body.put("rewardParams", rewardParams);
            body.put("taskActivityId", taskActivityId);
            body.put("taskSource", "wallet");
            body.put("taskType", taskType);
            return call("alipay.content.interact.task.reward", "[" + body + "]");
        } catch (Throwable t) {
            return null;
        }
    }
}
