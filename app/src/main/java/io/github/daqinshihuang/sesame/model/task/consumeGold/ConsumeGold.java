/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.consumeGold;

import org.json.JSONArray;
import org.json.JSONObject;
import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.data.RuntimeInfo;
import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;

public class ConsumeGold extends ModelTask {
    private static final String TAG = ConsumeGold.class.getSimpleName();

    /** 正常轮询间隔：6 小时 */
    private static final long RUN_INTERVAL_MS = 21600000L;
    /** 被风控验证拦下的轮次缩短到 1 小时，验证通过后能尽快恢复，而不是干等 6 小时 */
    private static final long RISK_RETRY_DELAY_MS = 3600000L;
    /** 单轮最多投币次数：服务端 tokenLeftAmount 异常大时避免无上限循环 */
    private static final int MAX_PROMO_LOOP = 20;
    /** taskV2 领取后需要复核列表，最多复核两轮，防止列表抖动导致无限递归 */
    private static final int MAX_TASK_PASS = 2;

    /** 本轮是否已被风控验证拦下：拦下后不再发起后续请求，避免继续撞风控 */
    private boolean riskBlocked;
    /** 本轮是否已提示过风控：每轮只提示一条，日志里看得见又不刷屏 */
    private boolean riskLogged;

    @Override
    public String getName() {
        return "消费金";
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        return modelFields;
    }

    public Boolean check() {
        if (TaskCommon.IS_ENERGY_TIME) {
            return false;
        }
        long executeTime = RuntimeInfo.getInstance().getLong("consumeGold", 0);
        return System.currentTimeMillis() - executeTime >= RUN_INTERVAL_MS;
    }

    public void run() {
        riskBlocked = false;
        riskLogged = false;
        boolean finished = false;
        try {
            // 本轮闸门：每日预算 + 单轮请求预算 + 同 key 尝试上限 + 连续失败熔断
            ConsumeGoldRequestGate.beginRound();
            signinCalendar();
            if (riskBlocked || checkStopped("签到")) {
                return;
            }
            taskV2Index("CG_TASK_LIST", 1);
            if (riskBlocked || checkStopped("任务列表")) {
                return;
            }
            taskV2Index("HOME_NAVIGATION", 1);
            if (riskBlocked || checkStopped("首页导航任务")) {
                return;
            }
            taskV2Index("CG_SIGNIN_AD_FEEDS", 1);
            if (riskBlocked || checkStopped("签到广告任务")) {
                return;
            }
            taskV2Index("SURPRISE_TASK", 1);
            if (riskBlocked || checkStopped("惊喜任务")) {
                return;
            }
            taskV2Index("CG_BROWSER_AD_FEEDS", 1);
            if (riskBlocked || checkStopped("浏览广告任务")) {
                return;
            }
            consumeGoldIndex();
            finished = true;
        } catch (Throwable t) {
            Log.err(TAG, "start.run err:", t);
        } finally {
            // 只有整条链路跑完才按 6 小时节流；风控与熔断/异常都缩短到 1 小时重试，
            // 否则一次失败就要空等 6 小时，表现为「一整天都不干活」
            long delay = (riskBlocked || !finished) ? RISK_RETRY_DELAY_MS : RUN_INTERVAL_MS;
            RuntimeInfo.getInstance().put("consumeGold", System.currentTimeMillis() + delay - RUN_INTERVAL_MS);
        }
    }

    /** 熔断后记录并停止后续步骤，避免风控/繁忙/上限下仍按轮次继续打。 */
    private static boolean checkStopped(String stage) {
        if (!ConsumeGoldRequestGate.isStopped()) {
            return false;
        }
        Log.record("消费金⏹️" + stage + "提前结束：" + ConsumeGoldRequestGate.stopDetail());
        return true;
    }

    /**
     * 风控/二次验证判定：命中后本轮直接放弃剩余步骤，并在运行日志里留下一条可读提示。
     * <p>原先这些应答只写抓包日志、且失败文案取 resultDesc（1009 应答没有该字段），
     * 用户侧看到的就是「消费金跑了但什么都没发生」。
     */
    private boolean checkRiskBlocked(JSONObject jo, String scene) {
        if (jo == null || !MessageUtil.isRiskControl(jo)) {
            return false;
        }
        riskBlocked = true;
        if (!riskLogged) {
            riskLogged = true;
            Log.record("消费金⛔需要二次验证/被风控拦截（" + scene + "），本轮跳过；完成支付宝验证后自动恢复");
        }
        return true;
    }

    /** 失败原因：依次取常见文案字段，避免 1009/风控类应答因缺 resultDesc 而打出空串 */
    private static String failReason(JSONObject jo) {
        if (jo == null) {
            return "空响应";
        }
        String[] fields = {"resultDesc", "errorMessage", "memo", "desc", "errorMsg", "resultCode", "errorTip"};
        for (String field : fields) {
            String text = jo.optString(field, "");
            if (!text.isEmpty()) {
                return text;
            }
        }
        return jo.toString();
    }

    private void taskV2Index(String taskSceneCode, int pass) {
        boolean doubleCheck = false;
        try {
            String s = ConsumeGoldRpcCall.taskV2Index(taskSceneCode);
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONArray taskList = jo.optJSONArray("taskList");
                if (taskList == null) {
                    return;
                }
                for (int i = 0; i < taskList.length(); i++) {
                    if (ConsumeGoldRequestGate.isStopped()) {
                        break;
                    }
                    jo = taskList.getJSONObject(i);
                    JSONObject extInfo = jo.getJSONObject("extInfo");
                    String taskStatus = extInfo.getString("taskStatus");
                    String title = extInfo.getString("title");
                    String taskId = extInfo.getString("actionBizId");
                    if ("TO_RECEIVE".equals(taskStatus)) {
                        taskV2TriggerReceive(taskId, title);
                    } else if ("NONE_SIGNUP".equals(taskStatus)) {
                        taskV2TriggerSignUp(taskId);
                        ConsumeGoldRequestGate.pause(1000L);
                        taskV2TriggerSend(taskId);
                        doubleCheck = true;
                    } else if ("SIGNUP_COMPLETE".equals(taskStatus)) {
                        taskV2TriggerSend(taskId);
                        doubleCheck = true;
                    }
                    if (riskBlocked || ConsumeGoldRequestGate.isStopped()) {
                        return;
                    }
                }
                if (doubleCheck && pass < MAX_TASK_PASS) {
                    taskV2Index(taskSceneCode, pass + 1);
                }
            } else {
                if (checkRiskBlocked(jo, taskSceneCode)) {
                    return;
                }
                Log.record("消费金⚠️任务列表[" + taskSceneCode + "]获取失败:" + failReason(jo));
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskV2Index err:", t);
        }
    }

    private void taskV2TriggerReceive(String taskId, String name) {
        try {
            String s = ConsumeGoldRpcCall.taskV2TriggerReceive(taskId);
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                int receiveAmount = jo.optInt("receiveAmount", 0);
                Log.other("赚消费金💰[" + name + "]#" + receiveAmount);
            } else {
                checkRiskBlocked(jo, "领取任务");
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskV2TriggerReceive err:", t);
        }
    }

    private void taskV2TriggerSignUp(String taskId) {
        try {
            String s = ConsumeGoldRpcCall.taskV2TriggerSignUp(taskId);
            JSONObject jo = new JSONObject(s);
            if (!jo.optBoolean("success")) {
                checkRiskBlocked(jo, "报名任务");
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskV2TriggerSignUp err:", t);
        }
    }

    private void taskV2TriggerSend(String taskId) {
        try {
            String s = ConsumeGoldRpcCall.taskV2TriggerSend(taskId);
            JSONObject jo = new JSONObject(s);
            if (!jo.optBoolean("success")) {
                checkRiskBlocked(jo, "提交任务");
            }
        } catch (Throwable t) {
            Log.err(TAG, "taskV2TriggerSend err:", t);
        }
    }

    private void consumeGoldIndex() {
        try {
            String s = ConsumeGoldRpcCall.consumeGoldIndex();
            JSONObject jo = new JSONObject(s);
            if (!jo.optBoolean("success")) {
                if (checkRiskBlocked(jo, "消费金首页")) {
                    return;
                }
                Log.record("消费金⚠️首页信息获取失败:" + failReason(jo));
                return;
            }
            JSONObject homePromoInfoDTO = jo.optJSONObject("homePromoInfoDTO");
            JSONArray homePromoTokenDTOList = homePromoInfoDTO == null
                    ? null : homePromoInfoDTO.optJSONArray("homePromoTokenDTOList");
            if (homePromoTokenDTOList == null) {
                return;
            }
            int tokenLeftAmount = 0;
            for (int i = 0; i < homePromoTokenDTOList.length(); i++) {
                jo = homePromoTokenDTOList.getJSONObject(i);
                if ("CONSUME_GOLD".equals(jo.optString("tokenType"))) {
                    tokenLeftAmount = jo.optInt("tokenLeftAmount", 0);
                }
            }
            int loop = Math.min(tokenLeftAmount, MAX_PROMO_LOOP);
            for (int j = 0; j < loop; j++) {
                if (ConsumeGoldRequestGate.isStopped()) {
                    break;
                }
                jo = new JSONObject(ConsumeGoldRpcCall.promoTrigger());
                if (jo.optBoolean("success")) {
                    JSONObject homePromoPrizeInfoDTO = jo.getJSONObject("homePromoPrizeInfoDTO");
                    int quantity = homePromoPrizeInfoDTO.optInt("quantity", 0);
                    Log.other("赚消费金💰[投5币抽]#" + quantity);
                    if (homePromoPrizeInfoDTO.has("promoAdvertisementInfo")) {
                        JSONObject promoAdvertisementInfo = homePromoPrizeInfoDTO
                                .getJSONObject("promoAdvertisementInfo");
                        String outBizNo = promoAdvertisementInfo.getString("outBizNo");
                        ConsumeGoldRpcCall.advertisement(outBizNo);
                    }
                } else if (checkRiskBlocked(jo, "投币抽奖")) {
                    return;
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "consumeGoldIndex err:", t);
        }
    }

    private void signinCalendar() {
        try {
            String s = ConsumeGoldRpcCall.signinCalendar();
            JSONObject jo = new JSONObject(s);
            if (!jo.optBoolean("success")) {
                if (checkRiskBlocked(jo, "签到")) {
                    return;
                }
                Log.record("消费金⚠️签到状态获取失败:" + failReason(jo));
                return;
            }
            boolean signed = jo.optBoolean("isSignInToday", false);
            if (!signed) {
                jo = new JSONObject(ConsumeGoldRpcCall.openBoxAward());
                if (jo.optBoolean("success")) {
                    int amount = jo.optInt("amount", 0);
                    Log.other("消费金签到💰[" + amount + "金币]");
                } else {
                    checkRiskBlocked(jo, "签到开箱");
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "signinCalendar err:", t);
        }
    }
}
