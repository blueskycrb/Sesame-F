package io.github.daqinshihuang.sesame.model.task.rewardSupport;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 奖励任务（{@code rewardSupport/IsolatedRewardTask}、{@code dailyCash/DailyCash}）RPC 统一入口。
 *
 * <p>收口 IsolatedRewardTask.Run.query/onceToday 与 DailyCash 的签到日历 / 累计收益 / 签到 /
 * 满额领取与调试探针全部 {@code ApplicationHook.requestString}：先经
 * {@link RewardSupportRequestGate#allow(String, String)} 门控，再发请求，响应登记分级并走统一节拍；
 * 闸门拒绝返回空串（调用方已有空响应停止本轮的处理）。
 */
public final class RewardSupportRpcCall {

    private static final String TAG = "RewardSupportRpcCall";
    private static final String CASH_PREFIX = "alipay.membertangram.biz.rpc.newtaskcenter.";

    private RewardSupportRpcCall() {
    }

    /** 四参 RPC（原 IsolatedRewardTask / DailyCash 调用形态）。 */
    public static String call(String api, String data, int flag, int timeout) {
        String category = categoryOf(api, data);
        if (!RewardSupportRequestGate.allow(requestKey(api, data), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data, flag, timeout);
        } catch (Throwable t) {
            RewardSupportRequestGate.recordFailure();
            Log.i(TAG, "奖励任务请求异常[" + api + "]：" + t.getClass().getSimpleName());
            RewardSupportRequestGate.sleep();
            throw t instanceof RuntimeException ? (RuntimeException) t : new RuntimeException(t);
        }
        RewardSupportRequestGate.record(resp);
        RewardSupportRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 两参 RPC（兼容无 flag/timeout 的调用形态）。 */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!RewardSupportRequestGate.allow(requestKey(api, data), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            RewardSupportRequestGate.recordFailure();
            Log.i(TAG, "奖励任务请求异常[" + api + "]：" + t.getClass().getSimpleName());
            RewardSupportRequestGate.sleep();
            throw t instanceof RuntimeException ? (RuntimeException) t : new RuntimeException(t);
        }
        RewardSupportRequestGate.record(resp);
        RewardSupportRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 接口路径 → 奖励任务每日预算分类。 */
    static String categoryOf(String api, String data) {
        String a = api == null ? "" : api.trim();
        if (!a.startsWith(CASH_PREFIX)) {
            if (a.startsWith("alipay.") || a.startsWith("com.alipay.")) {
                return MemberActionBudget.CAT_REWARD_QUERY;
            }
            return MemberActionBudget.CAT_REWARD_OTHER;
        }
        String method = a.substring(CASH_PREFIX.length());
        if ("signStatusQuery".equals(method)) {
            return MemberActionBudget.CAT_REWARD_CASH_STATUS;
        }
        if ("benefitInfosQuery".equals(method)) {
            return MemberActionBudget.CAT_REWARD_CASH_BENEFIT;
        }
        if ("doSign".equals(method)) {
            return MemberActionBudget.CAT_REWARD_CASH_SIGN;
        }
        if ("receiveCash".equals(method)) {
            return MemberActionBudget.CAT_REWARD_CASH_RECEIVE;
        }
        return MemberActionBudget.CAT_REWARD_CASH_PROBE;
    }

    /** 同 key 去重键：接口路径 + 关键参数（activityId / taskCode 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体（JSON 数组首项或 JSON 对象）提取第一个关键参数，取不到返回空串。 */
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
            for (String key : new String[]{"activityId", "taskCode", "taskId", "sceneId", "outBizId",
                    "questionId", "source"}) {
                String value = jo.optString(key, "");
                if (!value.isEmpty()) {
                    return key + "=" + value;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }
}
