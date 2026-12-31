/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.promoprodRewards;

import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.rewardSupport.IsolatedRewardTask;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.TimeUtil;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * 实体红包（普通任务）查询与自动完成。
 * <p>
 * 只有「USER_TRIGGER + immediateClaim=true」的任务可以通过
 * alipay.promoprod.applet.trigger 的 signup/send 两段式直接发奖；
 * EVENT_TRIGGER（如填问卷领红包）必须真实在页面完成，这里只统计并明确记录。
 */
public final class PromoprodRewards extends IsolatedRewardTask {
    private static final String TASK_CEN_INFO = "MZVPQ0DScvD6NjaPJzk8iNRgSSvWpCuA";
    private static final String RPC_LIST = "alipay.promoprod.task.listQuery";
    private static final String RPC_TRIGGER = "alipay.promoprod.applet.trigger";
    private BooleanModelField claimCompleted;
    private BooleanModelField inspect;

    @Override
    public String getName() {
        return "实体红包";
    }

    @Override
    protected void addFields(ModelFields modelFields) {
        BooleanModelField booleanModelField = new BooleanModelField("inspect", "查询任务状态", false);
        this.inspect = booleanModelField;
        modelFields.addField(booleanModelField);
        BooleanModelField booleanModelField2 = new BooleanModelField("claimCompleted", "自动完成可直接发奖任务", false);
        this.claimCompleted = booleanModelField2;
        modelFields.addField(booleanModelField2);
    }

    @Override
    protected void execute(IsolatedRewardTask.Run run) throws Exception {
        if (!this.inspect.getValue().booleanValue() && !this.claimCompleted.getValue().booleanValue()) {
            Log.record(getName() + "：查询和自动完成开关均未开启");
            return;
        }
        JSONObject resp = run.query(RPC_LIST, "[{\"consultAccessFlag\":true,\"taskCenInfo\":\"" + TASK_CEN_INFO + "\"}]");
        JSONArray tasks = resp.optJSONArray("taskDetailList");
        if (tasks == null || tasks.length() > 100) {
            Log.record(getName() + "：任务列表格式不明确[" + resp.optString("resultMsg", resp.optString("errorMessage", "")) + "]");
            return;
        }
        int total = 0;
        int completed = 0;
        int eventTasks = 0;
        int done = 0;
        int failed = 0;
        for (int i = 0; i < tasks.length(); i++) {
            JSONObject task = tasks.optJSONObject(i);
            if (task == null) {
                continue;
            }
            total++;
            String title = taskTitle(task);
            String status = task.optString("taskProcessStatus");
            if ("RECEIVE_SUCCESS".equals(status)) {
                completed++;
                Log.i(getName(), "已完成[" + title + "]");
                continue;
            }
            if (!this.claimCompleted.getValue().booleanValue()) {
                Log.i(getName(), "待处理[" + title + "] status=" + status);
                continue;
            }
            String appletId = task.optString("taskId", "");
            if (appletId.isEmpty()) {
                JSONObject base = task.optJSONObject("taskBaseInfo");
                appletId = base == null ? "" : base.optString("appletId", "");
            }
            boolean direct = "USER_TRIGGER".equals(task.optString("sendCampTriggerType")) && isImmediateClaim(task);
            if (!direct || appletId.isEmpty()) {
                eventTasks++;
                Log.i(getName(), "需页面手动完成[" + title + "] status=" + status + " trigger=" + task.optString("sendCampTriggerType"));
                continue;
            }
            boolean canAccess = task.optBoolean("canAccess", false);
            boolean needSignUp = task.optBoolean("needSignUp", true);
            boolean ok = false;
            if (canAccess) {
                ok = trigger(run, appletId, "send");
            }
            if (!ok) {
                if (needSignUp && !canAccess) {
                    Log.i(getName(), "[" + title + "] 今日报名次数已用完");
                    failed++;
                    continue;
                }
                if (trigger(run, appletId, "signup")) {
                    TimeUtil.sleep(900);
                    ok = trigger(run, appletId, "send");
                }
            }
            if (ok) {
                done++;
                Log.record(getName() + "：完成任务[" + title + "]");
            } else {
                failed++;
                Log.i(getName(), "任务未成功[" + title + "]");
            }
        }
        String summary = getName() + "：任务=" + total + "，已完成=" + completed + "，本轮自动完成=" + done + "，事件任务=" + eventTasks + "，失败=" + failed;
        if (total > 0 && eventTasks == total - completed && done == 0) {
            summary += "（其余任务需在实体红包页面手动完成）";
        }
        Log.record(summary);
    }

    private boolean trigger(IsolatedRewardTask.Run run, String appletId, String stageCode) {
        try {
            JSONObject body = new JSONObject();
            body.put("appletId", appletId);
            body.put("retryFlag", "true");
            body.put("stageCode", stageCode);
            body.put("taskCenInfo", TASK_CEN_INFO);
            String raw = ApplicationHook.requestString(RPC_TRIGGER, "[" + body + "]", 1, -1);
            if (raw == null || raw.isEmpty()) {
                return false;
            }
            JSONObject resp = new JSONObject(raw);
            if (resp.optInt("error", 0) == 1009 || "访问被拒绝".equals(resp.optString("errorMessage"))) {
                run.postponeOneDay();
                Log.record(getName() + "：访问被拒绝，暂停24小时");
                return false;
            }
            JSONObject camp = resp.optJSONObject("campTriggerInfo");
            String status = camp == null ? "" : camp.optString("status");
            if (resp.optBoolean("success", false) && "SUCCESS".equals(status)) {
                return true;
            }
            Log.i(getName(), "trigger " + appletId + " " + stageCode + " 未成功 status=" + status
                    + " msg=" + resp.optString("sub_msg", resp.optString("msg", "")));
            return false;
        } catch (Throwable t) {
            Log.i(getName(), "trigger 异常: " + t.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean isImmediateClaim(JSONObject task) {
        JSONObject ext = task.optJSONObject("taskExtProps");
        if (ext != null) {
            String detail = ext.optString("TASK_MORPHO_DETAIL", "");
            if (!detail.isEmpty()) {
                try {
                    if (new JSONObject(detail).optBoolean("immediateClaim", false)) {
                        return true;
                    }
                } catch (JSONException ignored) {
                }
            }
        }
        JSONObject material = task.optJSONObject("taskMaterial");
        return material != null && material.optBoolean("immediateClaim", false);
    }

    private static String taskTitle(JSONObject task) {
        JSONObject material = task.optJSONObject("taskMaterial");
        if (material != null) {
            String main = material.optString("taskMainTitle", "");
            String sub = material.optString("subTitle", "");
            if (!main.isEmpty()) {
                return sub.isEmpty() ? main : main + "(" + sub + ")";
            }
            if (!sub.isEmpty()) {
                return sub;
            }
        }
        JSONObject base = task.optJSONObject("taskBaseInfo");
        if (base != null) {
            String name = base.optString("appletName", "");
            if (!name.isEmpty()) {
                return name;
            }
        }
        return task.optString("taskId", "未知任务");
    }
}
