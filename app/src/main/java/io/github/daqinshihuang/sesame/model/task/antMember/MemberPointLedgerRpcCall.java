package io.github.daqinshihuang.sesame.model.task.antMember;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 会员积分流水 RPC 统一入口（{@code MemberPointLedger}）。
 *
 * <p>请求先经 {@link MemberPointLedgerRequestGate#allow(String, int)} 门控，
 * 再发请求、按响应分级登记并走统一节拍；闸门拒绝或异常返回空串。
 */
public final class MemberPointLedgerRpcCall {

    private static final String TAG = "MemberPointLedgerRpcCall";

    /** 会员积分余额信息。 */
    public static final String API_POINT_INFO = "com.alipay.alipaymember.biz.rpc.member.h5.queryMemberInfo";
    /** 会员积分流水（按类型分页）。 */
    public static final String API_POINT_RECORD = "com.alipay.alipaymember.biz.rpc.member.h5.queryPointRecordV2";

    private MemberPointLedgerRpcCall() {
    }

    /**
     * 统一调用：门控 → 请求 → 分级登记 → 节拍；拒绝或异常返回空串。
     *
     * @param api         接口名
     * @param data        请求体
     * @param key         同 key 去重键
     * @param maxAttempts 同 key 最多尝试次数
     */
    public static String call(String api, String data, String key, int maxAttempts) {
        if (!MemberPointLedgerRequestGate.allow(key, maxAttempts)) {
            return "";
        }
        String raw;
        try {
            raw = ApplicationHook.requestString(api, data, 1, 0);
        } catch (Throwable t) {
            MemberPointLedgerRequestGate.recordFailure();
            Log.i(TAG, "积分流水请求异常[" + api + "]：" + t.getClass().getSimpleName());
            MemberPointLedgerRequestGate.sleep();
            return "";
        }
        if (raw == null || raw.trim().isEmpty()) {
            MemberPointLedgerRequestGate.recordFailure();
            MemberPointLedgerRequestGate.sleep();
            return "";
        }
        try {
            MemberPointLedgerRequestGate.record(new JSONObject(raw));
        } catch (Throwable t) {
            MemberPointLedgerRequestGate.recordFailure();
        }
        MemberPointLedgerRequestGate.sleep();
        return raw;
    }
}
