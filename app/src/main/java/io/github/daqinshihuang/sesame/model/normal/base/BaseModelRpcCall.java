package io.github.daqinshihuang.sesame.model.normal.base;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 基础配置自主 RPC 列表（{@code BaseModel#taskRpcRequest}）统一请求入口。
 *
 * <p>先经 {@link BaseModelRequestGate#allow(String, String)} 门控，再发请求，响应登记分级
 * 并走统一节拍；闸门拒绝或异常返回空串。
 */
public final class BaseModelRpcCall {

    private static final String TAG = "BaseModelRpcCall";

    private BaseModelRpcCall() {
    }

    /** 统一调用：门控 → 发请求 → 登记结果 → 节拍；拒绝或异常返回空串。 */
    public static String call(String methodName, String requestData) {
        String category = categoryOf(methodName, requestData);
        if (!BaseModelRequestGate.allow(requestKey(methodName, requestData), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(methodName, requestData);
        } catch (Throwable t) {
            BaseModelRequestGate.recordFailure();
            Log.i(TAG, "自主RPC请求异常[" + methodName + "]：" + t.getClass().getSimpleName());
            BaseModelRequestGate.sleep();
            return "";
        }
        BaseModelRequestGate.record(resp);
        BaseModelRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 自主 RPC 全部归入同一每日预算分类。 */
    static String categoryOf(String methodName, String requestData) {
        return MemberActionBudget.CAT_BASE_RPC;
    }

    /** 同 key 去重键：方法名 + 请求体（同一方法同一参数不重复硬刷）。 */
    static String requestKey(String methodName, String requestData) {
        String name = methodName == null ? "" : methodName.trim();
        String data = requestData == null ? "" : requestData.trim();
        return data.isEmpty() ? name : name + "|" + data;
    }
}
