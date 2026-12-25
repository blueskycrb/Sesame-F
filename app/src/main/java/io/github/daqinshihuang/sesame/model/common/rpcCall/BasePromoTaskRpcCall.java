package io.github.daqinshihuang.sesame.model.common.rpcCall;

import java.util.LinkedHashSet;
import java.util.Set;

import org.json.JSONArray;
import org.json.JSONObject;
import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.model.task.TaskRewardPolicy;
import io.github.daqinshihuang.sesame.model.task.greenFinance.GreenFinanceRequestGate;
import io.github.daqinshihuang.sesame.model.task.greenFinance.GreenFinanceResultPolicy;
import io.github.daqinshihuang.sesame.model.task.greenFinance.GreenFinanceRpcCall;
import io.github.daqinshihuang.sesame.util.JsonUtil;
import io.github.daqinshihuang.sesame.util.Log;

/**
 * **推广类**任务的公共基类：以 {@code appletId} 定位任务，查询任务、触发动作（报名/完成/领奖）、签到。
 * <p>接口域为 {@code com.alipay.loanpromoweb.promo.*}，即支付宝推广平台的那套任务协议
 * （{@code appletId + stageCode + taskCenId}，状态 {@code NONE_SIGNUP / SIGNUP_COMPLETE / TO_RECEIVE}）。
 * 接入同一套协议的模块直接继承即可，不必各写一份；当前由绿色经营任务使用。
 * <p>注意：这里只是**推广类**任务的基类，不是所有任务 RPC 的基类（森林/庄园/海洋等各有自己的接口域）。
 *
 * @author xiong
 */
public class BasePromoTaskRpcCall {

    /**
     * 查询任务
     *
     * @param appletId appletId
     * @return 结果
     */
    public static String taskQuery(String appletId) {
        return GreenFinanceRpcCall.call("com.alipay.loanpromoweb.promo.task.taskQuery",
                "[{\"appletId\":\"" + appletId + "\",\"completedBottom\":true}]");
    }

    /**
     * 触发任务
     *
     * @param appletId  appletId
     * @param stageCode stageCode
     * @param taskCenId 任务ID
     * @return 结果
     */
    public static String taskTrigger(String appletId, String stageCode, String taskCenId) {
        return GreenFinanceRpcCall.call("com.alipay.loanpromoweb.promo.task.taskTrigger",
                "[{\"appletId\":\"" + appletId + "\",\"stageCode\":\"" + stageCode + "\",\"taskCenId\":\"" + taskCenId
                        + "\"}]");
    }


    public static String signInTrigger(String sceneId) {
        return GreenFinanceRpcCall.call("com.alipay.loanpromoweb.promo.signin.trigger",
                "[{\"extInfo\":{},\"sceneId\":\"" + sceneId + "\"}]");
    }

    /**
     * 公共做任务
     * 使用taskQuery查询任务，taskTrigger触发任务（根据taskProcessStatus状态，报名signup->完成send->领奖receive）。
     * <p>状态到动作的映射由 {@link TaskRewardPolicy#promoActions(String)} 统一给出：
     * <ul>
     *   <li>{@code NONE_SIGNUP}：先报名再完成，完成后重查列表，确认待领奖再领；</li>
     *   <li>{@code SIGNUP_COMPLETE}：直接完成，再重查确认是否转待领奖；</li>
     *   <li>{@code TO_RECEIVE}：直接领奖；</li>
     *   <li>其他状态（含未知）：不触发任何动作，避免盲发请求。</li>
     * </ul>
     * 同一 taskId 在一次列表里只处理一次；失败时按 {@link GreenFinanceResultPolicy}
     * 分级决定是继续下一条还是停下整列。
     *
     * @param appletId appletId
     * @param tag 类名
     * @param name 中文说明
     */
    public static void doTask(String appletId, String tag, String name) {
        if (appletId == null || appletId.trim().isEmpty()) {
            return;
        }
        if (GreenFinanceRequestGate.isStopped()) {
            return;
        }
        try {
            String s = taskQuery(appletId);
            JSONObject jo = new JSONObject(s);
            GreenFinanceResultPolicy.Outcome queryOutcome = GreenFinanceResultPolicy.classify(jo);
            if (!GreenFinanceResultPolicy.isSuccessLike(queryOutcome)) {
                if (queryOutcome == GreenFinanceResultPolicy.Outcome.RISK_CONTROL) {
                    TaskCommon.noteRiskControl(tag);
                }
                Log.i(tag + ".doTask.taskQuery", GreenFinanceResultPolicy.descOf(jo));
                return;
            }
            JSONObject result = jo.optJSONObject("result");
            JSONArray taskDetailList = result == null ? null : result.optJSONArray("taskDetailList");
            if (taskDetailList == null) {
                return;
            }
            Set<String> handled = new LinkedHashSet<>();
            for (int i = 0; i < taskDetailList.length(); i++) {
                if (GreenFinanceRequestGate.isStopped()) {
                    break;
                }
                JSONObject taskDetail = taskDetailList.optJSONObject(i);
                if (taskDetail == null) {
                    continue;
                }
                //EVENT_TRIGGER、USER_TRIGGER
                String type = taskDetail.optString("sendCampTriggerType", "");
                if (!"USER_TRIGGER".equals(type) && !"EVENT_TRIGGER".equals(type)) {
                    continue;
                }
                String taskId = taskDetail.optString("taskId", "").trim();
                if (taskId.isEmpty() || !handled.add(taskId)) {
                    continue;
                }
                String status = taskDetail.optString("taskProcessStatus", "");
                String[] actions = TaskRewardPolicy.promoActions(status);
                boolean acted = false;
                boolean stop = false;
                for (String action : actions) {
                    if (GreenFinanceRequestGate.isStopped()) {
                        return;
                    }
                    int resultCode = triggerStage(appletId, taskId, action, tag);
                    if (resultCode < 0) {
                        stop = true;
                        break;
                    }
                    if (resultCode == 0) {
                        break;
                    }
                    acted = true;
                    if (TaskRewardPolicy.isPromoSubmitAction(action)) {
                        // 报名/完成后状态异步推进：重查一次列表，必要时接管领奖
                        String latest = queryTaskStatus(appletId, taskId);
                        if (!latest.isEmpty()) {
                            status = latest;
                        }
                        boolean hasReceive = false;
                        for (String item : actions) {
                            if (GreenFinanceRequestGate.isStopped()) {
                                break;
                            }
                            if ("receive".equals(item)) {
                                hasReceive = true;
                            }
                        }
                        if (!hasReceive && TaskRewardPolicy.isClaimable(status)) {
                            int receiveCode = triggerStage(appletId, taskId, "receive", tag);
                            if (receiveCode < 0) {
                                stop = true;
                                break;
                            }
                            if (receiveCode > 0) {
                                acted = true;
                            }
                        }
                    }
                }
                if (acted) {
                    String title = TaskRewardPolicy.displayTitle(
                            JsonUtil.getValueByPath(taskDetail, "taskExtProps.TASK_MORPHO_DETAIL.title"), taskId);
                    Log.other(name + "[" + title + "]任务完成");
                }
                if (stop) {
                    return;
                }
            }
        } catch (Throwable th) {
            Log.i(tag, "doTask err:");
            Log.printStackTrace(tag, th);
        }
    }

    /**
     * 按动作名触发一次推广任务接口。
     *
     * @return 1 成功；0 失败但可继续；-1 结果分级要求停止整列
     */
    private static int triggerStage(String appletId, String taskId, String action, String tag) {
        if (!TaskRewardPolicy.isPromoAction(action)) {
            return 0;
        }
        if (GreenFinanceRequestGate.isStopped()) {
            return -1;
        }
        try {
            JSONObject jo = new JSONObject(taskTrigger(appletId, action, taskId));
            GreenFinanceResultPolicy.Outcome outcome = GreenFinanceResultPolicy.classify(jo);
            if (GreenFinanceResultPolicy.isSuccessLike(outcome)) {
                return 1;
            }
            if (outcome == GreenFinanceResultPolicy.Outcome.RISK_CONTROL) {
                TaskCommon.noteRiskControl(tag);
            }
            Log.i(tag + ".doTask." + action, GreenFinanceResultPolicy.descOf(jo));
            return GreenFinanceResultPolicy.shouldStopLoop(outcome) ? -1 : 0;
        } catch (Throwable th) {
            Log.err(tag, "doTask." + action + " err:", th);
            return 0;
        }
    }

    /** 重查任务列表，返回指定 taskId 的最新 taskProcessStatus；查不到返回空串。 */
    private static String queryTaskStatus(String appletId, String taskId) {
        try {
            JSONObject jo = new JSONObject(taskQuery(appletId));
            if (!GreenFinanceResultPolicy.isSuccessLike(GreenFinanceResultPolicy.classify(jo))) {
                return "";
            }
            JSONObject result = jo.optJSONObject("result");
            JSONArray details = result == null ? null : result.optJSONArray("taskDetailList");
            if (details == null) {
                return "";
            }
            for (int i = 0; i < details.length(); i++) {
                if (GreenFinanceRequestGate.isStopped()) {
                    return "";
                }
                JSONObject detail = details.optJSONObject(i);
                if (detail != null && taskId.equals(detail.optString("taskId", "").trim())) {
                    return detail.optString("taskProcessStatus", "");
                }
            }
        } catch (Throwable th) {
            Log.err("doTask", "queryTaskStatus err:", th);
        }
        return "";
    }

}
