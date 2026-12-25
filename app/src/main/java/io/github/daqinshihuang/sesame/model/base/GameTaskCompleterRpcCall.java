package io.github.daqinshihuang.sesame.model.base;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 游戏任务补做 RPC 调用（统一请求入口）。
 *
 * <p>全部请求先经 {@link GameTaskCompleterRequestGate#allow(String, String)} 门控，再发请求，
 * 响应登记分级并走统一节拍；闸门拒绝或异常返回空串（调用方按未成功处理，不占当日配额）。
 */
public final class GameTaskCompleterRpcCall {

    private static final String TAG = "GameTaskCompleterRpcCall";

    private GameTaskCompleterRpcCall() {
    }

    /** 游戏中心查询组件（只读）。 */
    public static String queryGameComponent(String data) {
        return call("com.alipay.gamecenteruprod.biz.rpc.queryGameComponent", data);
    }

    /** 游戏中心进入游戏 / 游玩时长上报（写动作）。 */
    public static String submitUserAction(String api, String data) {
        return call(api, data);
    }

    /** 事件上报（只写动作）。 */
    public static String submitEvent(String data) {
        return call("com.alipay.gameevent.biz.rpc.submitEvent", data);
    }

    /** 跳转任务补做（淘宝生活）。 */
    public static String finishJumpTask(String data) {
        return call("mtop.aplatform.taobaolife.get", data);
    }

    /** 统一调用：门控 → 发请求 → 登记结果 → 节拍；拒绝或异常返回空串。 */
    static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!GameTaskCompleterRequestGate.allow(requestKey(api, data), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            GameTaskCompleterRequestGate.recordFailure();
            Log.i(TAG, "游戏任务补做请求异常[" + api + "]：" + t.getClass().getSimpleName());
            GameTaskCompleterRequestGate.sleep();
            return "";
        }
        GameTaskCompleterRequestGate.record(resp);
        GameTaskCompleterRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 接口 → 游戏任务补做每日预算分类。 */
    static String categoryOf(String api, String data) {
        String a = api == null ? "" : api.trim();
        if (a.contains("taobaolife") || a.contains("aplatform")) {
            return MemberActionBudget.CAT_GAMECOMPLETE_THIRD;
        }
        if (a.contains("queryGameComponent") || a.contains("query") || a.contains("get")) {
            return MemberActionBudget.CAT_GAMECOMPLETE_QUERY;
        }
        if (a.contains("submit") || a.contains("report")) {
            return MemberActionBudget.CAT_GAMECOMPLETE_ACTION;
        }
        return MemberActionBudget.CAT_GAMECOMPLETE_ACTION;
    }

    /** 同 key 去重键：接口 + 关键参数（appId / eventId / bizType 等）。 */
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
            if (jo != null) {
                for (String key : new String[]{"appId", "gameId", "eventId", "bizType", "bizKey"}) {
                    String value = jo.optString(key, "");
                    if (!value.isEmpty()) {
                        return key + "=" + value;
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return t.length() > 40 ? t.substring(0, 40) : t;
    }
}
