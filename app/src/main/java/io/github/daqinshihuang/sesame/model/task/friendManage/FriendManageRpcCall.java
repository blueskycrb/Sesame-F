/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.friendManage;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * 好友关系管理 RPC 调用（统一请求入口）。
 * 删除接口: alipay.mobile.relation.handleFriendship（bizType=2 为删除动作）
 *
 * <p>全部请求先经 {@link FriendManageRequestGate#allow(String, String)} 门控，再发请求，
 * 响应登记分级并走统一节拍；闸门拒绝返回空串（调用方已有空/异常处理）。
 */
public final class FriendManageRpcCall {

    private static final String VERSION = "20250818";
    private static final String TAG = "FriendManageRpcCall";
    private static final String API_DELETE = "alipay.mobile.relation.handleFriendship";
    private static final String API_REMARK = "alipay.mobile.relation.setRemark";

    private FriendManageRpcCall() {
    }

    /**
     * 删除好友。
     * 抓包样本: {"alipayAccount":"1xx****xx06","bizType":"2","targetUserId":"2088..."}
     */
    public static String handleFriendship(String targetUserId, String alipayAccount) {
        String args = "[{\"alipayAccount\":\"" + alipayAccount + "\",\"bizType\":\"2\",\"targetUserId\":\"" + targetUserId + "\"}]";
        return call(API_DELETE, args);
    }

    /**
     * 设置好友备注名。
     * 接口名已由抓包日志确认(alipay.mobile.relation.setRemark), 参数结构待真机验证。
     */
    public static String setRemark(String targetUserId, String alipayAccount, String remarkName) {
        String args = "[{\"alipayAccount\":\"" + alipayAccount + "\",\"remarkName\":\"" + remarkName + "\",\"targetUserId\":\"" + targetUserId + "\"}]";
        return call(API_REMARK, args);
    }

    /** 统一调用：门控 → 发请求 → 登记结果 → 节拍；拒绝或异常返回空串。 */
    static String call(String api, String data) {
        String category = categoryOf(api, data);
        if (!FriendManageRequestGate.allow(requestKey(api, data), category)) {
            return "";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, data);
        } catch (Throwable t) {
            FriendManageRequestGate.recordFailure();
            Log.i(TAG, "好友管理请求异常[" + api + "]：" + t.getClass().getSimpleName());
            FriendManageRequestGate.sleep();
            return "";
        }
        FriendManageRequestGate.record(resp);
        FriendManageRequestGate.sleep();
        return resp == null ? "" : resp;
    }

    /** 接口路径 → 好友管理每日预算分类。 */
    static String categoryOf(String api, String data) {
        String a = api == null ? "" : api.trim();
        if (a.contains("handleFriendship")) {
            return MemberActionBudget.CAT_FM_DELETE;
        }
        if (a.contains("setRemark")) {
            return MemberActionBudget.CAT_FM_REMARK;
        }
        return MemberActionBudget.CAT_FM_OTHER;
    }

    /** 同 key 去重键：接口路径 + 关键参数（targetUserId 等）。 */
    static String requestKey(String api, String data) {
        String name = api == null ? "" : api.trim();
        String detail = detailOf(data);
        return detail.isEmpty() ? name : name + "|" + detail;
    }

    /** 从请求体（JSON 数组首项或 JSON 对象）提取 targetUserId 等关键参数。 */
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
            for (String key : new String[]{"targetUserId", "userId", "alipayAccount", "remarkName"}) {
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
