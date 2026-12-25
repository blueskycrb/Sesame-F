package io.github.daqinshihuang.sesame.util;

import org.json.JSONObject;

/** 只格式化已拿到的结果，不查询、修改余额或重试任务。 */
public final class ActionDetail {
    private ActionDetail() {}

    public static String amount(JSONObject data, String field, String unit) {
        long n = data == null ? -1 : data.optLong(field, -1);
        return n >= 0 ? n + unit : "未知";
    }

    public static String manure(JSONObject result) {
        if (result == null) return "未知";
        JSONObject data = result.optJSONObject("taobaoData");
        if (data == null) {
            try {
                data = new JSONObject(result.optString("taobaoData", ""));
            } catch (Exception ignored) {
                data = result;
            }
        }
        return amount(data.isNull("currentCost") ? result : data, "currentCost", "g");
    }

    public static String summary(String name, String interruption, boolean pending, int lines,
                                 String elapsed, int calls, long rpcMs) {
        String state = interruption != null ? interruption : pending ? "仍有待办"
                : lines == 0 ? "本轮无操作记录" : "本轮结束";
        return name + " · " + state + "｜耗时" + elapsed + "｜过程记录" + lines
                + "条｜接口调用" + calls + "次" + (calls > 0 ? "，累计" + rpcMs + "毫秒" : "");
    }
}
