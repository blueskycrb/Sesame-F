/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.antMember;

import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.ThrottleRetry;
import java.util.Iterator;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

public class AntInsurance {
    private static final String TAG = "AntInsurance";

    /**
     * 蚂蚁保障请求闸门：独立于会员主轮，共享每日预算；
     * 节拍 500ms + 0~350ms 抖动，单轮 60 次、12 轮、单 key 3 次。
     * 底层仍走 {@link ThrottleRetry}（限流 1009 的退避与全局 suspend 保留）。
     */
    private static final MemberRequestGate GATE = new MemberRequestGate("insurance",
            new MemberActionPacer(60, 500L, 350L, 3), new MemberLoopGuard(60, 12, 3, 3, 3),
            BaseAntMember::consumeBudget);

    /** 统一请求封装：预算 / 尝试上限 → ThrottleRetry 退避调用 → 结果登记 → 节拍等待。 */
    private static JSONObject call(String category, String key, int maxAttempts,
                                   ThrottleRetry.RawCall raw) {
        if (GATE.isStopped() || !GATE.tryRequest(key, maxAttempts)
                || !GATE.consumeBudget(category)) {
            return null;
        }
        JSONObject jo = null;
        try {
            jo = ThrottleRetry.call(TAG + " " + key, raw);
        } catch (Throwable t) {
            Log.i(TAG, key + " err:");
            Log.printStackTrace(TAG, t);
        }
        GATE.record(jo);
        GATE.sleep();
        return jo;
    }

    public static void executeTask(Set<String> set) {
        GATE.beginRound();
        if (set.contains("beanSignIn")) {
            beanSignIn();
        }
        if (set.contains("beanExchangeBubbleBoost")) {
            beanExchange("IT20230214000700069722");
        }
        if (set.contains("beanExchangeGoldenTicket")) {
            beanExchange("IT20240322000100086304");
        }
        if (set.contains("gainSumInsured")) {
            lotteryDraw();
            gainSumInsured();
        }
    }

    private static void gainSumInsured() {
        try {
            JSONObject jSONObject = call(MemberActionBudget.CAT_INSURANCE_QUERY, "gainList", 2,
                    AntInsuranceRpcCall::queryMultiSceneWaitToGainList);
            if (jSONObject != null && MessageUtil.checkSuccess(TAG, jSONObject).booleanValue()) {
                JSONObject data = jSONObject.optJSONObject("data");
                if (data == null) {
                    return;
                }
                Iterator<String> itKeys = data.keys();
                while (itKeys.hasNext()) {
                    if (GATE.isStopped()) {
                        break;
                    }
                    Object obj = data.get(itKeys.next());
                    if (obj instanceof JSONArray) {
                        JSONArray jSONArray = (JSONArray) obj;
                        for (int i = 0; i < jSONArray.length(); i++) {
                            if (GATE.isStopped()) {
                                break;
                            }
                            gainMyAndFamilySumInsured(jSONArray.getJSONObject(i));
                        }
                    } else if (obj instanceof JSONObject) {
                        JSONObject jSONObject3 = (JSONObject) obj;
                        if (jSONObject3.length() != 0) {
                            gainMyAndFamilySumInsured(jSONObject3);
                        }
                    }
                }
            }
        } catch (Throwable th) {
            String str = TAG;
            Log.i(str, "gainSumInsured err:");
            Log.printStackTrace(str, th);
        }
    }

    private static void gainMyAndFamilySumInsured(JSONObject jSONObject) {
        if (jSONObject == null || jSONObject.optInt("sendType", 2) != 1) {
            return;
        }
        try {
            jSONObject.put("entrance", "jkj_zhima_dairy66");
            JSONObject jSONObject2 = call(MemberActionBudget.CAT_INSURANCE_ACTION, "gain", 30,
                    () -> AntInsuranceRpcCall.gainMyAndFamilySumInsured(jSONObject));
            if (jSONObject2 != null && MessageUtil.checkSuccess(TAG, jSONObject2).booleanValue()) {
                JSONObject data = jSONObject2.optJSONObject("data");
                JSONObject gain = data == null ? null : data.optJSONObject("gainSumInsuredDTO");
                Log.other("蚂蚁保障🛡️领取保障金#获得["
                        + (gain == null ? "" : gain.optString("gainSumInsuredYuan")) + "元保额]");
            }
        } catch (Throwable th) {
            String str = TAG;
            Log.i(str, "gainMyAndFamilySumInsured err:");
            Log.printStackTrace(str, th);
        }
    }

    private static void lotteryDraw() {
        if (Status.hasFlagToday("insurance::lotteryDraw").booleanValue()) {
            return;
        }
        try {
            JSONObject jSONObject = call(MemberActionBudget.CAT_INSURANCE_QUERY, "lotteryNum", 2,
                    AntInsuranceRpcCall::queryAvailableNum);
            String str = TAG;
            if (jSONObject != null && MessageUtil.checkSuccess(str, jSONObject).booleanValue()) {
                JSONObject result = jSONObject.optJSONObject("result");
                if (result != null && result.optInt("num", 0) == 3) {
                    JSONObject jSONObject2 = call(MemberActionBudget.CAT_INSURANCE_ACTION,
                            "lotteryDraw", 1, AntInsuranceRpcCall::lotteryDraw);
                    if (jSONObject2 == null || !MessageUtil.checkSuccess(str, jSONObject2).booleanValue()) {
                        return;
                    }
                    JSONArray jSONArray = jSONObject2.optJSONArray("result");
                    if (jSONArray != null) {
                        for (int i = 0; i < jSONArray.length(); i++) {
                            JSONObject prize = jSONArray.optJSONObject(i);
                            if (prize != null) {
                                Log.other("蚂蚁保障🛡️天天领取保障福利#获得["
                                        + prize.optString("prizeName") + "]");
                            }
                        }
                    }
                }
                Status.flagToday("insurance::lotteryDraw");
            }
        } catch (Throwable th) {
            String str2 = TAG;
            Log.i(str2, "lotteryDraw err:");
            Log.printStackTrace(str2, th);
        }
    }

    private static void beanSignIn() {
        try {
            JSONObject jSONObject = call(MemberActionBudget.CAT_INSURANCE_QUERY, "beanSignQuery", 2,
                    AntInsuranceRpcCall::beanQuerySignInProcess);
            String str = TAG;
            JSONObject result = jSONObject == null ? null : jSONObject.optJSONObject("result");
            if (jSONObject != null && MessageUtil.checkSuccess(str, jSONObject).booleanValue()
                    && result != null && result.optBoolean("canPush")) {
                JSONObject jSONObject2 = call(MemberActionBudget.CAT_INSURANCE_ACTION,
                        "beanSignIn", 1, AntInsuranceRpcCall::beanSignInTrigger);
                if (jSONObject2 != null && MessageUtil.checkSuccess(str, jSONObject2).booleanValue()) {
                    JSONObject result2 = jSONObject2.optJSONObject("result");
                    JSONArray prizes = result2 == null ? null : result2.optJSONArray("prizeSendOrderDTOList");
                    JSONObject first = prizes == null ? null : prizes.optJSONObject(0);
                    Log.other("蚂蚁保障🛡️安心豆签到#获得["
                            + (first == null ? "" : first.optString("prizeName")) + "]");
                }
            }
        } catch (Throwable th) {
            String str2 = TAG;
            Log.i(str2, "beanSignIn err:");
            Log.printStackTrace(str2, th);
        }
    }

    private static void beanExchange(String str) {
        try {
            JSONObject jSONObject = call(MemberActionBudget.CAT_INSURANCE_QUERY, "beanAccount", 4,
                    () -> AntInsuranceRpcCall.queryUserAccountInfo("INS_BLUE_BEAN"));
            String str2 = TAG;
            if (jSONObject == null || !MessageUtil.checkSuccess(str2, jSONObject).booleanValue()) {
                return;
            }
            JSONObject result = jSONObject.optJSONObject("result");
            /*
             * 服务端并非所有账号都带 userCurrentPoint：缺字段是正常的业务差异，
             * 以前直接 getInt 会抛 JSONException 并写一条异常栈，日志里看着像崩溃，这里静默跳过。
             */
            if (result == null || !result.has("userCurrentPoint")) {
                return;
            }
            int i = result.optInt("userCurrentPoint", 0);
            if (i <= 0) {
                return;
            }
            JSONObject jSONObject2 = call(MemberActionBudget.CAT_INSURANCE_QUERY,
                    "beanDetail:" + str, 2, () -> AntInsuranceRpcCall.beanExchangeDetail(str));
            if (jSONObject2 != null && MessageUtil.checkSuccess(str2, jSONObject2).booleanValue()) {
                /*
                 * result → rspContext → params → exchangeDetail → itemExchangeConsultDTO 逐层 opt：
                 * 服务端改结构或不下发某层都是正常业务差异，直取会抛 JSONException 写一整段栈，
                 * 缺任何一层就静默跳过，日志里只留真正需要排查的异常。
                 */
                JSONObject result2 = jSONObject2.optJSONObject("result");
                JSONObject rspContext = result2 == null ? null : result2.optJSONObject("rspContext");
                JSONObject params = rspContext == null ? null : rspContext.optJSONObject("params");
                JSONObject exchangeDetail = params == null ? null : params.optJSONObject("exchangeDetail");
                JSONObject consult = exchangeDetail == null
                        ? null : exchangeDetail.optJSONObject("itemExchangeConsultDTO");
                if (consult == null) {
                    return;
                }
                String itemName = exchangeDetail.optString("itemName", "");
                int cost = consult.optInt("realConsumePointAmount", 0);
                if (!consult.optBoolean("canExchange", false) || cost <= 0 || cost > i) {
                    return;
                }
                JSONObject exchangeJo = call(MemberActionBudget.CAT_INSURANCE_ACTION,
                        "beanExchange:" + str, 2, () -> AntInsuranceRpcCall.beanExchange(str, cost));
                if (exchangeJo != null && MessageUtil.checkSuccess(str2, exchangeJo).booleanValue()) {
                    Log.other("蚂蚁保障🛡️安心豆兑换[" + itemName + "]#消耗[" + cost + "安心豆]");
                }
            }
        } catch (Throwable th) {
            String str3 = TAG;
            Log.i(str3, "beanExchange err:");
            Log.printStackTrace(str3, th);
        }
    }
}
