/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.antMember;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Objects;
import java.util.function.Supplier;

import io.github.daqinshihuang.sesame.model.extensions.ExtensionsHandle;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TimeUtil;

public class MerchantService {
    private static final String TAG = MerchantService.class.getSimpleName();

    /**
     * 商家服务请求闸门：独立于会员主轮（由会员轮内按开关调用），共享每日预算；
     * 节拍 1000ms + 0~400ms 抖动，单轮 60 次、12 轮、单 key 3 次。
     * <p>原来 taskActionProduce 每次固定 sleep 5000ms，KMDK 循环 sleep 500ms；
     * 统一改由闸门按「最小间隔 + 抖动」控制，并在风控 / 上限 / 繁忙 / 连续失败时熔断。
     */
    private static final MemberRequestGate GATE = new MemberRequestGate("merchantService",
            new MemberActionPacer(60, 1000L, 400L, 3), new MemberLoopGuard(60, 12, 3, 3, 3),
            BaseAntMember::consumeBudget);

    /** 统一请求封装：预算 / 尝试上限 → 发请求 → 结果分级登记 → 节拍等待。被闸门拒绝时返回 null。 */
    private static JSONObject rpc(String category, String key, int maxAttempts,
                                  Supplier<String> call) {
        if (GATE.isStopped() || !GATE.tryRequest(key, maxAttempts)
                || !GATE.consumeBudget(category)) {
            return null;
        }
        JSONObject jo = null;
        try {
            String raw = call.get();
            if (raw != null && !raw.isEmpty()) {
                jo = new JSONObject(raw);
            }
        } catch (Throwable t) {
            Log.err(TAG, key + " err:", t);
        }
        GATE.record(jo);
        GATE.sleep();
        return jo;
    }

    public static Boolean transcodeCheck() {
        // 独立入口：跨调用保留当日熔断与计数，跨天自动重置
        GATE.beginDayIfNeeded();
        try {
            JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_CHECK, "transcodeCheck", 2,
                    MerchantServiceRpcCall::transcodeCheck);
            if (jo == null || !MessageUtil.checkSuccess(TAG, jo)) {
                return false;
            }
            JSONObject data = jo.optJSONObject("data");
            if (data != null && data.optBoolean("isOpened")) {
                return true;
            }
            Log.record("商家服务🏪未开通");
        } catch (Throwable t) {
            Log.err(TAG, "transcodeCheck err:", t);
        }
        return false;
    }

    private static void zcjSignIn() {
        if (Status.hasFlagToday("zcj::signIn")) {
            return;
        }
        try {
            JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_SIGN, "zcjSignQuery", 2,
                    MerchantServiceRpcCall::zcjSignInQuery);
            if (jo == null || !MessageUtil.checkSuccess(TAG, jo)) {
                return;
            }
            JSONObject data = jo.optJSONObject("data");
            JSONObject button = data == null ? null : data.optJSONObject("button");
            if (button == null) {
                return;
            }
            // status: UNRECEIVED RECEIVED
            boolean signed = Objects.equals("RECEIVED", button.optString("status"));
            if (!signed) {
                JSONObject exec = rpc(MemberActionBudget.CAT_MERCHANT_SIGN, "zcjSignExecute", 2,
                        MerchantServiceRpcCall::zcjSignInExecute);
                if (exec != null && MessageUtil.checkSuccess(TAG, exec)) {
                    JSONObject execData = exec.optJSONObject("data");
                    if (execData != null) {
                        int todayReward = execData.optInt("todayReward", 0);
                        String widgetName = execData.optString("widgetName", "");
                        Log.other("商家服务🏪完成[" + widgetName + "]#获得[" + todayReward + "商家积分]");
                        signed = true;
                    }
                }
            }
            if (signed) {
                Status.flagToday("zcj::signIn");
            }
        } catch (Throwable t) {
            Log.err(TAG, "zcjSignIn err:", t);
        }
    }

    public static void taskListQueryV2() {
        GATE.beginRound();
        zcjSignIn();
        ExtensionsHandle.handleAlphaRequest("merchantService", "doHideTask", null);
        try {
            JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_QUERY, "taskListQueryV2", 2,
                    MerchantServiceRpcCall::taskListQueryV2);
            if (jo == null || !MessageUtil.checkSuccess(TAG, jo)) {
                return;
            }
            JSONObject data = jo.optJSONObject("data");
            JSONArray modules = data == null ? null : data.optJSONArray("moduleList");
            if (modules == null) {
                return;
            }
            for (int i = 0; i < modules.length(); i++) {
                if (GATE.isStopped()) {
                    break;
                }
                JSONObject module = modules.optJSONObject(i);
                if (module == null || !Objects.equals("MORE", module.optString("planCode"))) {
                    // planCode: SERVICE MORE
                    continue;
                }
                JSONArray taskList = module.optJSONArray("taskList");
                if (taskList != null) {
                    taskListProcessing(taskList);
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskListQueryV2 err:", t);
        }
        ballQueryV1();
    }

    private static void taskListProcessing(JSONArray taskList) {
        try {
            for (int i = 0; i < taskList.length(); i++) {
                if (GATE.isStopped()) {
                    break;
                }
                JSONObject task = taskList.optJSONObject(i);
                if (task == null) {
                    continue;
                }
                String status = task.optString("status", "");
                // UNRECEIVED PROCESSING NEED_RECEIVE
                if (Objects.equals("NEED_RECEIVE", status)) {
                    continue;
                }
                if (task.has("extendLog")) {
                    taskFinish(task);
                } else {
                    String actionCode = getActionCode(task);
                    if (!taskQueryByActionCode(actionCode)) {
                        continue;
                    }
                    if (Objects.equals("UNRECEIVED", status)) {
                        if (!taskReceive(task)) {
                            continue;
                        }
                    }
                    // PROCESSING
                    taskActionProduce(task, actionCode);
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskListProcessing err:", t);
        }
    }

    private static void taskFinish(JSONObject task) {
        try {
            JSONObject extendLog = task.getJSONObject("extendLog");
            JSONObject bizExtMap = extendLog.getJSONObject("bizExtMap");
            String bizId = bizExtMap.getString("bizId");
            JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_ACTION, "taskFinish:" + bizId, 2,
                    () -> MerchantServiceRpcCall.taskFinish(bizId));
            if (jo != null && MessageUtil.checkSuccess(TAG, jo)) {
                String title = task.optString("title", "");
                String reward = task.optString("reward", "");
                Log.other("商家服务🏪[" + title + "]#获得[" + reward + "商家积分]");
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskFinish err:", t);
        }
    }

    private static String getActionCode(JSONObject task) {
        String actionCode = null;
        try {
            JSONObject button = task.optJSONObject("button");
            JSONObject extInfo = button == null ? null : button.optJSONObject("extInfo");
            if (extInfo != null && extInfo.has("actionCode")) {
                actionCode = extInfo.getString("actionCode") + "_VIEWED";
            } else if (task.has("sendPointImmediately")) {
                actionCode = task.getString("taskCode") + "_VIEWED";
            }
        } catch (Throwable t) {
            Log.err(TAG, "getActionCode err:", t);
        }
        return actionCode;
    }

    private static boolean taskQueryByActionCode(String actionCode) {
        if (actionCode == null) {
            return false;
        }
        JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_QUERY, "queryAction:" + actionCode, 2,
                () -> MerchantServiceRpcCall.taskQueryByActionCode(actionCode));
        return jo != null && MessageUtil.checkSuccess(TAG, jo);
    }

    private static boolean taskReceive(JSONObject task) {
        try {
            String taskCode = task.getString("taskCode");
            JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_ACTION, "taskReceive:" + taskCode, 2,
                    () -> MerchantServiceRpcCall.taskReceive(taskCode));
            return jo != null && MessageUtil.checkSuccess(TAG, jo);
        } catch (Throwable t) {
            Log.err(TAG, "taskReceive err:", t);
        }
        return false;
    }

    private static void taskActionProduce(JSONObject task, String actionCode) {
        try {
            int count = task.getInt("target") - task.getInt("current");
            if (count <= 0) {
                return;
            }
            String title = task.optString("title", "");
            for (int i = 0; i < count; i++) {
                if (GATE.isStopped()) {
                    break;
                }
                JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_ACTION, "produce:" + actionCode, 12,
                        () -> MerchantServiceRpcCall.taskActionProduce(actionCode));
                if (jo != null && MessageUtil.checkSuccess(TAG, jo)) {
                    Log.other("商家服务🏪完成[" + title + "]");
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskActionProduce err:", t);
        }
    }

    private static void ballQueryV1() {
        if (GATE.isStopped()) {
            return;
        }
        try {
            JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_QUERY, "ballQueryV1", 2,
                    MerchantServiceRpcCall::ballQueryV1);
            if (jo == null || !MessageUtil.checkSuccess(TAG, jo)) {
                return;
            }
            JSONObject data = jo.optJSONObject("data");
            JSONArray pointBalls = data == null ? null : data.optJSONArray("pointBalls");
            if (pointBalls == null) {
                return;
            }
            for (int i = 0; i < pointBalls.length(); i++) {
                if (GATE.isStopped()) {
                    break;
                }
                JSONObject ball = pointBalls.optJSONObject(i);
                if (ball == null) {
                    continue;
                }
                String id = ball.optString("id", "");
                if (id.isEmpty()) {
                    continue;
                }
                ballReceive(id, ball.optString("name", ""));
            }
        } catch (Throwable t) {
            Log.err(TAG, "ballQueryV1 err:", t);
        }
    }

    private static void ballReceive(String ballId, String ballName) {
        JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_ACTION, "ballReceive:" + ballId, 1,
                () -> MerchantServiceRpcCall.ballReceive(ballId));
        if (jo != null && MessageUtil.checkSuccess(TAG, jo)) {
            JSONObject data = jo.optJSONObject("data");
            String pointReceived = data == null ? "" : data.optString("pointReceived", "");
            Log.other("商家服务🏪领取[" + ballName + "]#获得[" + pointReceived + "商家积分]");
        }
    }

    public static void merchantKMDK() {
        GATE.beginRound();
        if (TimeUtil.isNowAfterTimeStr("0600") && TimeUtil.isNowBeforeTimeStr("1200")) {
            merchantKMDKSignIn();
        }
        merchantKMDKSignUp();
    }

    private static void merchantKMDKSignIn() {
        JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_SIGN, "kmdkSignInQuery", 2,
                MerchantServiceRpcCall::KMDKQueryActivity);
        if (jo == null || !MessageUtil.checkSuccess(TAG, jo)) {
            return;
        }
        if (Objects.equals("SIGN_IN_ENABLE", jo.optString("signInStatus", ""))) {
            // 接口结构会变：部分账号/活动期不返回 activityNo，按缺省跳过，不抛异常刷屏
            String activityNo = jo.optString("activityNo", "");
            if (activityNo.isEmpty()) {
                return;
            }
            JSONObject exec = rpc(MemberActionBudget.CAT_MERCHANT_SIGN, "kmdkSignIn:" + activityNo, 1,
                    () -> MerchantServiceRpcCall.KMDKSignIn(activityNo));
            if (exec != null && MessageUtil.checkResultCode(TAG, exec)) {
                Log.other("商家服务🏪[开门打卡签到成功]");
            }
        }
    }

    private static void merchantKMDKSignUp() {
        if (Status.hasFlagToday("kmdk::signUp")) {
            return;
        }
        try {
            String today = Log.getFormatDate().replace("-", "");
            boolean hasSignUp = false;
            for (int i = 0; i < 5; i++) {
                if (GATE.isStopped()) {
                    break;
                }
                JSONObject jo = rpc(MemberActionBudget.CAT_MERCHANT_SIGN, "kmdkSignUpQuery", 5,
                        MerchantServiceRpcCall::KMDKQueryActivity);
                if (jo == null || !MessageUtil.checkSuccess(TAG, jo)) {
                    continue;
                }
                String activityNo = jo.optString("activityNo", "");
                // 字段缺失或格式变化（如没有 "日期" 段）时直接结束，避免 IndexOutOfBounds / JSONException
                String[] activityParts = activityNo.split("_");
                if (activityParts.length < 3) {
                    break;
                }
                if (!today.equals(activityParts[2])) {
                    break;
                } else if (Objects.equals("SIGN_UP", jo.optString("signUpStatus", ""))) {
                    Log.record("开门打卡今日已报名！");
                    hasSignUp = true;
                    break;
                } else if (Objects.equals("UN_SIGN_UP", jo.optString("signUpStatus", ""))) {
                    String activityPeriodName = jo.optString("activityPeriodName", "开门打卡");
                    JSONObject signUpJo = rpc(MemberActionBudget.CAT_MERCHANT_SIGN,
                            "kmdkSignUp:" + activityNo, 1,
                            () -> MerchantServiceRpcCall.KMDKSignUp(activityNo));
                    if (signUpJo != null && MessageUtil.checkSuccess(TAG, signUpJo)) {
                        Log.other("商家服务🏪报名[" + activityPeriodName + "开门打卡]");
                        hasSignUp = true;
                        break;
                    }
                }
            }
            if (hasSignUp) {
                Status.flagToday("kmdk::signUp");
            }
        } catch (Throwable t) {
            Log.err(TAG, "merchantKMDKSignUp err:", t);
        }
    }
}
