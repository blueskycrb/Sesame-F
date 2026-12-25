package io.github.daqinshihuang.sesame.model.task.friend;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 自动加好友直连 RPC 统一入口（甜品大战排行等）。
 *
 * <p>先经 {@link FriendAddRequestGate#allow(String, String)} 门控，再发请求，响应登记分级
 * 并走统一节拍；闸门拒绝返回空串。
 */
public final class FriendAddRpcCall {

    private static final String TAG = "FriendAddRpcCall";

    private FriendAddRpcCall() {
    }

    /** 统一调用：门控 → 发请求 → 登记结果 → 节拍；拒绝或异常返回空串。 */
    public static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!FriendAddRequestGate.allow(requestKey(api, data), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            FriendAddRequestGate.recordFailure();
            Log.i(TAG, "好友添加请求异常[" + api + "]：" + t.getClass().getSimpleName());
            FriendAddRequestGate.sleep();
            return "";
        }
        FriendAddRequestGate.record(resp);
        FriendAddRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 接口路径 → 自动加好友每日预算分类。 */
    static String categoryOf(String api, String data) {
        String a = api == null ? "" : api.trim();
        if (a.contains("queryDessertBattleRankInfo")) {
            return MemberActionBudget.CAT_FRIEND_RANK;
        }
        if (a.contains("getRecommendList")) {
            return MemberActionBudget.CAT_FRIEND_RECOMMEND;
        }
        if (a.contains("addFriendRequest")) {
            return MemberActionBudget.CAT_FRIEND_ADD;
        }
        return MemberActionBudget.CAT_FRIEND_OTHER;
    }

    /** 同 key 去重键：接口路径 + 关键参数（targetUserId / source 等）。 */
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
            for (String key : new String[]{"targetUserId", "source", "userId"}) {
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
