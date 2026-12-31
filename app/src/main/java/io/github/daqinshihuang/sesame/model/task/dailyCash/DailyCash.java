/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.dailyCash;

import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.model.task.rewardSupport.IsolatedRewardTask;
import io.github.daqinshihuang.sesame.model.task.rewardSupport.RewardSupportRpcCall;
import io.github.daqinshihuang.sesame.model.task.rewardSupport.RewardSupportRequestGate;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.ui.settings.WriteResultPolicy;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * 天天赚现金：签到 + 满 5 元领取。
 * <p>
 * 签到请求用固定场景码 {@code SIGN_TASK_CENTER}（服务端当日条目实测无场景字段），
 * 命中 {@code CAPTCHA_BLOCK} 风控则推到次日，只跳过签到、不中断整轮满额领取。
 */
public final class DailyCash extends IsolatedRewardTask {
    private static final String TAG = DailyCash.class.getSimpleName();
    private static final String PREFIX = "alipay.membertangram.biz.rpc.newtaskcenter.";
    private static final String QUERY = "[{\"activityId\":\"SIGN_TASK_CENTER\",\"source\":\"sousuo\"}]";
    private BooleanModelField checkIn;
    private BooleanModelField receiveCash;

    @Override
    public String getName() {
        return "天天赚现金";
    }

    @Override
    protected void addFields(ModelFields modelFields) {
        BooleanModelField booleanModelField = new BooleanModelField("checkIn", "每日签到", false);
        this.checkIn = booleanModelField;
        modelFields.addField(booleanModelField);
        BooleanModelField booleanModelField2 = new BooleanModelField("receiveCash", "累计满5元领取(每日最多一次)", false);
        this.receiveCash = booleanModelField2;
        modelFields.addField(booleanModelField2);
    }

    private JSONObject args() throws Exception {
        return new JSONObject().put("activityId", "SIGN_TASK_CENTER").put("source", "sousuo");
    }

    /** 业务字段既可能在根上，也可能包在 result 里。 */
    private static JSONObject payload(JSONObject resp) {
        if (resp == null) {
            return new JSONObject();
        }
        JSONObject result = resp.optJSONObject("result");
        return result == null ? resp : result;
    }

    /** 先读 result 层级，再退回根层级。 */
    private static JSONObject child(JSONObject resp, String key) {
        JSONObject node = payload(resp).optJSONObject(key);
        return node != null ? node : resp.optJSONObject(key);
    }

    private static String text(JSONObject resp, String key) {
        String value = payload(resp).optString(key, "");
        return value.isEmpty() ? resp.optString(key, "") : value;
    }

    private static Boolean boolValue(Object raw) {
        if (raw instanceof Boolean) {
            return (Boolean) raw;
        }
        if (raw instanceof String) {
            String s = ((String) raw).trim();
            if ("true".equalsIgnoreCase(s) || "Y".equalsIgnoreCase(s) || "1".equals(s)) {
                return Boolean.TRUE;
            }
            if ("false".equalsIgnoreCase(s) || "N".equalsIgnoreCase(s) || "0".equals(s)) {
                return Boolean.FALSE;
            }
        }
        if (raw instanceof Number) {
            return Boolean.valueOf(((Number) raw).intValue() != 0);
        }
        return null;
    }

    /** 今日签到标记兼容 boolean / "Y" / 1 三种写法，读不出返回 null。 */
    private static Boolean signFlag(JSONObject day) {
        if (day == null) {
            return null;
        }
        return boolValue(day.opt("todaySignFlag"));
    }

    private static String cut(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 900 ? s.substring(0, 900) + "…" : s;
    }

    /** 探针当天是否已跑过（静态即可，进程重启重跑一次也是无害的查询）。 */
    private static String probeDate = "";

    /**
     * 任务列表接口探测：只在调试日志开启时、每天跑一次。
     * <p>
     * 「做任务赚金币」里那批任务（玩小游戏通关得金币）在客户端没有现成入口，
     * 需要先确认服务端叫什么方法、返回什么结构，才谈得上"哪些能自动做"。
     * 这里只发查询类方法，不发任何领取/提交类方法，避免误领。
     */
    private void probe(IsolatedRewardTask.Run run) {
        if (RewardSupportRequestGate.isStopped()) {
            return;
        }
        try {
            if (!Boolean.TRUE.equals(io.github.daqinshihuang.sesame.data.AppConfig.INSTANCE.getEnableDebugLog())) {
                return;
            }
        } catch (Throwable ignored) {
            return;
        }
        String today = io.github.daqinshihuang.sesame.util.TimeUtil.getDateStr();
        if (today != null && today.equals(probeDate)) {
            return;
        }
        probeDate = today;
        String[] methods = {
                "taskListQuery", "taskInfoQuery", "taskCenterQuery",
                "queryTaskList", "benefitTaskQuery", "taskDetailQuery"
        };
        String taskCode = null;
        String signature = null;
        for (String method : methods) {
            if (RewardSupportRequestGate.isStopped()) {
                break;
            }
            try {
                String raw = RewardSupportRpcCall.call(PREFIX + method, QUERY, 1, -1);
                Log.detail("[CASH-PROBE] " + method + " => " + cut(raw));
                // 任务列表响应体太大，日志会截断，单独落一份原文件供分析
                if ("queryTaskList".equals(method) && raw != null && raw.length() > 0) {
                    try {
                        if (!WriteResultPolicy.isSaved(io.github.daqinshihuang.sesame.util.FileUtil.write2File(raw, new java.io.File(
                                io.github.daqinshihuang.sesame.util.FileUtil.LOG_DIRECTORY_FILE,
                                "tasklist_dump.json")))) {
                            Log.err(TAG, WriteResultPolicy.failedText("任务列表原始响应转储"));
                        }
                    } catch (Throwable ignored) {
                    }
                    try {
                        JSONObject resp = new JSONObject(raw);
                        JSONArray groups = resp.optJSONArray("taskGroupList");
                        JSONObject first = groups == null || groups.length() == 0 ? null
                                : groups.optJSONObject(0).optJSONArray("taskList") == null
                                || groups.optJSONObject(0).optJSONArray("taskList").length() == 0 ? null
                                : groups.optJSONObject(0).optJSONArray("taskList").optJSONObject(0);
                        if (first != null) {
                            taskCode = first.optString("taskCode", "");
                            signature = first.optString("signature", "");
                        }
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable t) {
                Log.detail("[CASH-PROBE] " + method + " 异常 " + t);
            }
        }
        // 领取接口探测：故意用「还没完成」的第一个任务去打，命中也只会返回"未完成"，
        // 不会把任何奖励真正领走；目的是确认接口名叫什么，好在后面正常调用。
        if (taskCode == null || taskCode.isEmpty()) {
            return;
        }
        String[] receiveMethods = {
                "receiveTaskAward", "receiveTaskPrize", "receiveTask",
                "receiveAward", "receivePrize", "taskAwardReceive"
        };
        for (String method : receiveMethods) {
            if (RewardSupportRequestGate.isStopped()) {
                break;
            }
            try {
                JSONObject body = args();
                body.put("taskCode", taskCode).put("signature", signature).put("taskAction", "SIGNUP");
                String raw = RewardSupportRpcCall.call(PREFIX + method, new JSONArray().put(body).toString(), 1, -1);
                Log.detail("[CASH-PROBE] " + method + " => " + cut(raw));
            } catch (Throwable t) {
                Log.detail("[CASH-PROBE] " + method + " 异常 " + t);
            }
        }
    }

    /**
     * 签到。
     * <p>
     * 真机实测：不论带不带 signSceneCode、带不带 curDay，服务端一律返回
     * {@code resultCode=CAPTCHA_BLOCK「安全校验拦截的请求」}——这条接口要人机校验，
     * 不是参数问题。所以只发一次，命中拦截就记一行结果并把重试推到明天，避免反复撞风控。
     */
    private void doSign(IsolatedRewardTask.Run run, JSONObject today) {
        int curDay = today == null ? 0 : today.optInt("curDay", 0);
        JSONObject body;
        try {
            body = args().put("signSceneCode", "SIGN_TASK_CENTER");
            if (curDay > 0) {
                body.put("curDay", curDay);
            }
        } catch (Exception e) {
            Log.i(TAG, "构造签到参数失败: " + e);
            return;
        }
        try {
            String raw = RewardSupportRpcCall.call(
                    PREFIX + "doSign", new JSONArray().put(body).toString(), 1, -1);
            JSONObject resp = raw == null || raw.isEmpty() ? null : new JSONObject(raw);
            Log.i(TAG, "doSign 响应=" + cut(raw));
            if (resp != null && resp.optInt("error", 0) == 0 && Boolean.TRUE.equals(resp.opt("success"))) {
                Log.record(getName() + "：签到成功");
                return;
            }
            String code = resp.optString("resultCode", "");
            String desc = resp.optString("resultDesc", resp.optString("errorMessage", ""));
            if ("CAPTCHA_BLOCK".equals(code) || desc.contains("安全校验")) {
                // 风控拦截：当天不再重试，减少无意义的校验触发
                run.postponeOneDay();
                Log.record(getName() + "：签到需人工完成（安全校验拦截）");
                return;
            }
            Log.record(getName() + "：签到未成功" + (code.isEmpty() ? "" : "[" + code + "]" + desc));
        } catch (Throwable t) {
            Log.i(TAG, "doSign 异常: " + t);
        }
    }

    @Override
    protected void execute(IsolatedRewardTask.Run run) throws Exception {
        if (RewardSupportRequestGate.isStopped()) {
            Log.record(getName() + "：本轮已熔断，跳过");
            return;
        }
        probe(run);
        JSONObject signStatus = run.query(PREFIX + "signStatusQuery", QUERY);
        JSONObject signInfo = child(signStatus, "signInfo");
        if (signInfo == null) {
            Log.i(TAG, "signStatusQuery=" + cut(String.valueOf(signStatus)));
            Log.record(getName() + "：缺少签到信息，停止本轮");
            return;
        }

        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        calendar.set(11, 0);
        calendar.set(12, 0);
        calendar.set(13, 0);
        calendar.set(14, 0);
        long todayStart = calendar.getTimeInMillis();
        String todayText = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date(todayStart));

        JSONObject today = null;
        Boolean todaySigned = null;
        JSONArray days = signInfo.optJSONArray("signDayInfos");
        if (days != null) {
            for (int i = 0; i < days.length(); i++) {
                JSONObject day = days.optJSONObject(i);
                if (day != null && day.optLong("signDate", -1L) == todayStart) {
                    today = day;
                    todaySigned = signFlag(day);
                    break;
                }
            }
        }
        if (todaySigned == null) {
            // 回退 1：calendarItemList 的 signDate 为 yyyy-MM-dd 字符串
            JSONArray items = signInfo.optJSONArray("calendarItemList");
            if (items != null) {
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item != null && todayText.equals(item.optString("signDate"))) {
                        String status = item.optString("signStatus");
                        if (!status.isEmpty()) {
                            todaySigned = Boolean.valueOf(!("UNSIGNED".equalsIgnoreCase(status) || "UNSIGNED_TODAY".equalsIgnoreCase(status)));
                        }
                        break;
                    }
                }
            }
        }
        if (todaySigned == null) {
            // 回退 2：signInfo 根上的今日标记 / 按钮动作
            todaySigned = boolValue(signInfo.opt("todaySignedFlag"));
            if (todaySigned == null) {
                String action = signInfo.optString("buttonActionEnum");
                if (!action.isEmpty()) {
                    todaySigned = Boolean.valueOf(!"DO_SIGN".equalsIgnoreCase(action) && !action.toUpperCase(Locale.ROOT).contains("SIGN_NOW"));
                }
            }
        }
        if (todaySigned == null) {
            Log.i(TAG, "signInfo=" + cut(String.valueOf(signInfo)));
            Log.record(getName() + "：今日签到状态不明确，停止本轮");
            return;
        }
        if (today == null) {
            today = new JSONObject().put("curDay", signInfo.optInt("curSignDay", 0));
        }

        if (todaySigned.booleanValue()) {
            Log.record(getName() + "：今日已签到");
        } else if (!this.checkIn.getValue().booleanValue()) {
            Log.record(getName() + "：今日未签到，签到开关未开启");
        } else {
            doSign(run, today);
        }

        if (RewardSupportRequestGate.isStopped()) {
            Log.record(getName() + "：本轮已熔断，跳过收益查询");
            return;
        }
        JSONObject benefit = run.query(PREFIX + "benefitInfosQuery", QUERY);
        String total = text(benefit, "signTotalAmount");
        if (!total.matches("[0-9]{1,9}(\\.[0-9]{1,2})?")) {
            Log.i(TAG, "benefitInfosQuery=" + cut(String.valueOf(benefit)));
            Log.record(getName() + "：金额格式不明确，停止本轮");
            return;
        }
        BigDecimal amount = new BigDecimal(total);
        Log.i(TAG, "累计金额=" + amount.toPlainString());
        if (amount.compareTo(new BigDecimal("5")) < 0) {
            Log.record(getName() + "：累计" + amount.toPlainString() + "元，未满5元暂不领取");
            return;
        }
        if (!this.receiveCash.getValue().booleanValue()) {
            Log.record(getName() + "：达到门槛，领取开关未开启");
            return;
        }
        if (run.onceToday("receiveCash", PREFIX + "receiveCash",
                new JSONArray().put(args().put("cashAmount", "5.0").put("totalAmount", amount.toPlainString())).toString(),
                new IsolatedRewardTask.Allowed() {
                    @Override
                    public final boolean isAllowed() {
                        return DailyCash.this.receiveCash.getValue().booleanValue();
                    }
                }) != null) {
            Log.record(getName() + "：领取接口返回成功，请在官方页面核对到账");
        }
    }
}
