package io.github.daqinshihuang.sesame.model.task.sesameTree;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.model.task.antMember.AntMemberRpcCall;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.StringUtil;

/**
 * 芝麻树：做任务领净化值 + 自动净化。
 * 放置在「其他」功能分组，独立于会员模块。
 */
public class SesameTree extends ModelTask {

    private static final String TAG = "SesameTree";
    private static final long TASK_WAIT_MS = 16_000L;
    private static final long CLEAN_INTERVAL_MS = 1_500L;
    private static final int MAX_CLEAN_CLICKS = 100;

    private BooleanModelField sesameTreeTask;
    private BooleanModelField sesameTreeAutoClean;

    /** 本轮是否因风控/验证提示中止 */
    private boolean stoppedByRisk;

    @Override
    public String getName() {
        return "芝麻树";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(sesameTreeTask = new BooleanModelField("sesameTreeTask", "芝麻树 | 做任务领净化值", false));
        modelFields.addField(sesameTreeAutoClean = new BooleanModelField("sesameTreeAutoClean", "芝麻树 | 自动净化", false));
        return modelFields;
    }

    @Override
    public Boolean check() {
        if (TaskCommon.IS_ENERGY_TIME) {
            return false;
        }
        return true;
    }

    @Override
    public void run() {
        try {
            stoppedByRisk = false;
            // 每轮重置统一节拍与守卫，并校验业务日预算
            SesameTreeRequestGate.beginRound();
            if (SesameTreeRequestGate.isStopped()) {
                return;
            }
            if (Boolean.TRUE.equals(sesameTreeTask.getValue())) {
                runTasks();
            }
            if (!stoppedByRisk && Boolean.TRUE.equals(sesameTreeAutoClean.getValue())) {
                runAutoClean();
            }
        } catch (Throwable t) {
            Log.record("芝麻树🌳执行异常: " + t.getMessage());
            Log.printStackTrace(TAG, t);
        }
    }

    /** 做任务领净化值：首页任务（浏览/复访）+ 赚净化值任务列表 */
    private void runTasks() {
        Log.record("芝麻树🌳开始做任务领净化值");
        Set<String> handled = new HashSet<>();

        JSONObject homeJson = parse(AntMemberRpcCall.getSesameTreeHomePage());
        if (homeJson == null) {
            Log.record("芝麻树🌳首页查询无响应");
            return;
        }
        if (checkRisk(homeJson)) {
            return;
        }
        if (!isOk(homeJson)) {
            logFailure("首页查询", homeJson);
            return;
        }
        JSONObject result = optPath(homeJson, "extInfo", "zhimaTreeHomePageQueryResult");
        if (result != null) {
            handleTasks(result.optJSONArray("browseTaskList"), handled);
            handleTasks(result.optJSONArray("taskStatusList"), handled);
        }
        if (stoppedByRisk) {
            return;
        }

        JSONObject listJson = parse(AntMemberRpcCall.getSesameTreeTaskList());
        if (listJson == null) {
            Log.record("芝麻树🌳净化值任务列表无响应");
            return;
        }
        if (checkRisk(listJson)) {
            return;
        }
        if (!isOk(listJson)) {
            logFailure("任务列表查询", listJson);
            return;
        }
        JSONObject ext = listJson.optJSONObject("extInfo");
        JSONArray tasks = null;
        if (ext != null) {
            JSONObject detail = ext.optJSONObject("taskDetailList");
            if (detail != null) {
                tasks = detail.optJSONArray("taskDetailList");
            }
            if (tasks == null) {
                tasks = ext.optJSONArray("taskDetailList");
            }
        }
        handleTasks(tasks, handled);

        Log.record("芝麻树🌳本轮任务处理完成，共处理 " + handled.size() + " 个任务");
    }

    private void handleTasks(JSONArray tasks, Set<String> handled) {
        if (tasks == null || tasks.length() == 0) {
            return;
        }
        for (int i = 0; i < tasks.length(); i++) {
            if (stoppedByRisk || SesameTreeRequestGate.isStopped()) {
                return;
            }
            JSONObject task = tasks.optJSONObject(i);
            if (task == null) {
                continue;
            }
            handleTask(task, handled);
        }
    }

    private void handleTask(JSONObject task, Set<String> handled) {
        String trigger = task.optString("sendCampTriggerType", "");
        if ("EVENT_TRIGGER".equals(trigger)) {
            return;
        }

        JSONObject base = task.optJSONObject("taskBaseInfo");
        String taskId = base == null ? "" : base.optString("appletId", "");
        if (StringUtil.isEmpty(taskId) && base != null) {
            taskId = base.optString("taskId", "");
        }
        if (StringUtil.isEmpty(taskId)) {
            taskId = task.optString("taskId", "");
        }
        if (StringUtil.isEmpty(taskId)) {
            return;
        }
        if (!handled.add(taskId)) {
            return;
        }

        String title = base == null ? "" : base.optString("appletName", "");
        if (StringUtil.isEmpty(title) && base != null) {
            title = base.optString("title", "");
        }
        if (StringUtil.isEmpty(title)) {
            title = task.optString("title", taskId);
        }
        // 需要邀请/下单/开通的任务无法自动完成，直接跳过
        if (title.contains("邀请") || title.contains("下单") || title.contains("开通")) {
            return;
        }

        String status = task.optString("taskProcessStatus", "");
        String prize = prizeName(task);

        if ("NOT_DONE".equals(status) || "SIGNUP_COMPLETE".equals(status)) {
            Log.record("芝麻树🌳[开始任务] " + title + (prize.isEmpty() ? "" : " (" + prize + ")"));
            if (SesameTreeRequestGate.isStopped() || !doTaskAction(taskId, "send", title)) {
                return;
            }
            SesameTreeRequestGate.pause(TASK_WAIT_MS);
            if (stoppedByRisk) {
                return;
            }
            if (doTaskAction(taskId, "receive", title)) {
                Log.record("芝麻树🌳[完成任务] " + title + " #" + (prize.isEmpty() ? "奖励已领取" : prize));
            }
        } else if ("TO_RECEIVE".equals(status)) {
            if (doTaskAction(taskId, "receive", title)) {
                Log.record("芝麻树🌳[领取奖励] " + title + " #" + (prize.isEmpty() ? "奖励已领取" : prize));
            }
        }
    }

    private boolean doTaskAction(String taskId, String stageCode, String title) {
        String raw = "send".equals(stageCode)
                ? AntMemberRpcCall.finishSesameTreeTask(taskId)
                : AntMemberRpcCall.receiveSesameTreeTaskReward(taskId);
        JSONObject json = parse(raw);
        if (json == null) {
            Log.record("芝麻树🌳[" + title + "] " + stageCode + " 无响应");
            return false;
        }
        if (checkRisk(json)) {
            return false;
        }
        if (isOk(json)) {
            return true;
        }
        String code = json.optString("resultCode", json.optString("errorCode", ""));
        String msg = json.optString("resultDesc", json.optString("errorMsg", json.optString("desc", "")));
        Log.record("芝麻树🌳[" + title + "] " + stageCode + "失败 " + code + (msg.isEmpty() ? "" : " " + msg));
        return false;
    }

    /** 自动净化：使用净化值点击净化芝麻树 */
    private void runAutoClean() {
        JSONObject homeJson = parse(AntMemberRpcCall.getSesameTreeHomePage());
        if (homeJson == null || !isOk(homeJson) || checkRisk(homeJson)) {
            return;
        }
        JSONObject result = optPath(homeJson, "extInfo", "zhimaTreeHomePageQueryResult");
        if (result == null) {
            return;
        }
        int score = result.optInt("purificationScore", result.optInt("currentCleanNum", 0));
        String treeCode = "ZHIMA_TREE";
        int clicks = score / 100;
        JSONArray trees = result.optJSONArray("trees");
        if (trees != null && trees.length() > 0) {
            JSONObject tree = trees.optJSONObject(0);
            if (tree != null) {
                treeCode = tree.optString("treeCode", treeCode);
                if (tree.has("remainPurificationClickNum")) {
                    clicks = Math.max(0, tree.optInt("remainPurificationClickNum", clicks));
                }
            }
        }
        if (clicks <= 0) {
            Log.record("芝麻树🌳无需净化（当前净化值 " + score + "，可点击 " + clicks + " 次）");
            return;
        }
        if (clicks > MAX_CLEAN_CLICKS) {
            clicks = MAX_CLEAN_CLICKS;
        }
        Log.record("芝麻树🌳开始自动净化，可点击 " + clicks + " 次");
        for (int i = 0; i < clicks; i++) {
            if (SesameTreeRequestGate.isStopped()) {
                Log.record("芝麻树🌳本轮已熔断，停止净化（" + SesameTreeRequestGate.stopDetail() + "）");
                return;
            }
            JSONObject cleanJson = parse(AntMemberRpcCall.cleanSesameTreeByClick(treeCode));
            if (cleanJson == null) {
                Log.record("芝麻树🌳净化无响应，停止");
                return;
            }
            if (checkRisk(cleanJson)) {
                return;
            }
            if (!isOk(cleanJson)) {
                logFailure("净化", cleanJson);
                return;
            }
            JSONObject ext = cleanJson.optJSONObject("extInfo");
            JSONObject cleanResult = ext == null ? null : ext.optJSONObject("zhimaTreeCleanAndPushResult");
            int newScore = cleanResult == null ? -1 : cleanResult.optInt("purificationScore", -1);
            if (newScore == -1 && ext != null) {
                newScore = ext.optInt("purificationScore", score - (i + 1) * 100);
            }
            int growth = -1;
            if (cleanResult != null) {
                JSONObject treeInfo = cleanResult.optJSONObject("currentTreeInfo");
                if (treeInfo != null) {
                    growth = treeInfo.optInt("scoreSummary", -1);
                }
            }
            String msg = "芝麻树🌳[净化]第" + (i + 1) + "次 | 剩:" + newScore + "g";
            if (growth != -1) {
                msg += " | 成长:" + growth;
            }
            Log.record(msg + " ✅");
            SesameTreeRequestGate.pause(CLEAN_INTERVAL_MS);
        }
    }

    private static JSONObject optPath(JSONObject json, String first, String second) {
        if (json == null) {
            return null;
        }
        JSONObject parent = json.optJSONObject(first);
        return parent == null ? null : parent.optJSONObject(second);
    }

    /** 解析任务奖励名称，便于日志区分净化值/能量 */
    private static String prizeName(JSONObject task) {
        String result = "";
        try {
            JSONArray prizes = task.optJSONArray("validPrizeDetailDTO");
            if (prizes == null || prizes.length() == 0) {
                prizes = task.optJSONArray("prizeDetailDTOList");
            }
            if (prizes != null && prizes.length() > 0) {
                JSONObject prize = prizes.optJSONObject(0);
                JSONObject base = prize == null ? null : prize.optJSONObject("prizeBaseInfoDTO");
                if (base != null) {
                    String raw = base.optString("prizeName", "");
                    if (raw.contains("能量")) {
                        Matcher m = Pattern.compile("(森林)?能量(\\d+g?)").matcher(raw);
                        result = m.find() ? m.group(0) : raw;
                    } else if (raw.contains("净化值")) {
                        Matcher m = Pattern.compile("(\\d+净化值|净化值\\d+)").matcher(raw);
                        result = m.find() ? m.group(1) : raw;
                    } else {
                        result = raw;
                    }
                }
            }
            if (result.isEmpty()) {
                JSONObject ext = task.optJSONObject("taskExtProps");
                if (ext != null && ext.has("TASK_MORPHO_DETAIL")) {
                    JSONObject detail = new JSONObject(ext.getString("TASK_MORPHO_DETAIL"));
                    String value = detail.optString("finishOneTaskGetPurificationValue", "");
                    if (!value.isEmpty() && !"0".equals(value)) {
                        result = value + "净化值";
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return result;
    }

    private static JSONObject parse(String raw) {
        if (StringUtil.isEmpty(raw)) {
            return null;
        }
        try {
            return new JSONObject(raw);
        } catch (Throwable t) {
            return null;
        }
    }

    private static boolean isOk(JSONObject json) {
        if (json == null) {
            return false;
        }
        if (json.optBoolean("success") || json.optBoolean("isSuccess")) {
            return true;
        }
        Object resultCode = json.opt("resultCode");
        if (resultCode == null) {
            return false;
        }
        String code = String.valueOf(resultCode).trim();
        return "SUCCESS".equalsIgnoreCase(code) || "100".equals(code) || "200".equals(code);
    }

    private boolean checkRisk(JSONObject json) {
        if (json == null) {
            return false;
        }
        if (MessageUtil.isSecurityVerify(json)) {
            stoppedByRisk = true;
            Log.record("芝麻树🌳触发风控/验证提示，已停止本轮");
            return true;
        }
        return false;
    }

    private static void logFailure(String action, JSONObject json) {
        String code = json.optString("resultCode", json.optString("errorCode", ""));
        String msg = json.optString("resultDesc", json.optString("errorMsg", json.optString("desc", "")));
        Log.record("芝麻树🌳" + action + "失败 " + code + (msg.isEmpty() ? "" : " " + msg));
    }

}
