package io.github.daqinshihuang.sesame.model.task.readingDada;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.StringUtil;

/**
 * 新村答题 RPC 调用（统一请求入口）。
 *
 * <p>全部请求先经 {@link ReadingDadaRequestGate#allow(String, String)} 门控，再发请求，
 * 响应登记分级并走统一节拍；闸门拒绝返回空串（调用方按未成功处理）。
 */
public class ReadingDadaRpcCall {
    private static final String VERSION = "1";
    private static final String TAG = "ReadingDadaRpcCall";
    private static final String API_QUESTION = "com.alipay.reading.game.dada.openDailyAnswer.getQuestion";
    private static final String API_ANSWER = "com.alipay.reading.game.dada.openDailyAnswer.submitAnswer";

    public static String submitAnswer(String activityId, String outBizId, String questionId, String answer) {
        String data = "[{\"activityId\":\"" + StringUtil.escapeJson(activityId) + "\",\"answer\":\"" + StringUtil.escapeJson(answer) + "\",\"dadaVersion\":\"1.3.0\"," +
                (StringUtil.isEmpty(outBizId) ? "" : "\"outBizId\":\"" + StringUtil.escapeJson(outBizId) + "\",") +
                "\"questionId\":\"" + StringUtil.escapeJson(questionId) + "\",\"version\":" + VERSION + "}]";
        return call(API_ANSWER, data);
    }

    public static String getQuestion(String activityId) {
        String data = "[{\"activityId\":\"" + StringUtil.escapeJson(activityId) + "\",\"dadaVersion\":\"1.3.0\",\"version\":" + VERSION + "}]";
        return call(API_QUESTION, data);
    }

    /** 统一调用：门控 → 发请求 → 登记结果 → 节拍；拒绝或异常返回空串。 */
    static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!ReadingDadaRequestGate.allow(requestKey(api, data), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            ReadingDadaRequestGate.recordFailure();
            Log.i(TAG, "新村答题请求异常[" + api + "]：" + t.getClass().getSimpleName());
            ReadingDadaRequestGate.sleep();
            return "";
        }
        ReadingDadaRequestGate.record(resp);
        ReadingDadaRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 接口路径 → 新村答题每日预算分类。 */
    static String categoryOf(String api, String data) {
        String a = api == null ? "" : api.trim();
        if (a.contains("getQuestion")) {
            return MemberActionBudget.CAT_RD_QUESTION;
        }
        if (a.contains("submitAnswer")) {
            return MemberActionBudget.CAT_RD_ANSWER;
        }
        return MemberActionBudget.CAT_RD_OTHER;
    }

    /** 同 key 去重键：接口路径 + 关键参数（activityId / questionId 等）。 */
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
            for (String key : new String[]{"questionId", "activityId", "outBizId"}) {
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
