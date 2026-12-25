package io.github.daqinshihuang.sesame.model.task.antOrchard;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.task.antFarm.AntFarmRpcCall;
import io.github.daqinshihuang.sesame.util.FileUtil;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.RandomUtil;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TimeUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 农场 · 庄园互通美食任务。
 * <p>用专属 source 进园查到联动任务：任务待办时施一次肥（消耗 600g），完成后领取美食道具。
 * 该任务与普通农场施肥共用当日次数，所以排在主施肥之前；遇到次数用尽落当日标记。
 */
public final class FarmOrchardLink {

    private static final String TAG = "FarmOrchardLink";

    private static final String FLAG_DONE = "FarmOrchardLink::done";

    private static final String SOURCE = "ZHUANGYUAN_QIPAO_GJSL";
    private static final String TASK_SCENE = "ANTFARM_ORCHARD_TASK_V2";
    private static final String TASK_TYPE = "CUISINE_TASK";

    private static final String STATUS_TODO = "TODO";
    private static final String STATUS_FINISHED = "FINISHED";
    private static final String STATUS_RECEIVED = "RECEIVED";

    private FarmOrchardLink() {
    }

    /**
     * @param reserveLastWatering 219 道具模式需保留最后 1 次施肥：本轮只记日志、不打完成标记
     */
    public static void start(String userId, boolean reserveLastWatering) {
        if (Status.hasFlagToday(FLAG_DONE)) {
            return;
        }
        if (userId == null || userId.isEmpty()) {
            userId = UserIdMap.getCurrentUid();
        }
        if (userId == null || userId.isEmpty()) {
            return;
        }
        try {
            JSONObject enterJo = MessageUtil.newJSONObject(
                    AntFarmRpcCall.enterFarmBySource(userId, SOURCE));
            if (enterJo == null || !Boolean.TRUE.equals(MessageUtil.checkResultCode(TAG, enterJo))) {
                Log.i(TAG, "进园无返回或失败，留待下轮");
                return;
            }
            OrchardRequestGate.pause(RandomUtil.delay());

            CuisineTask task = queryTask();
            if (task == null) {
                Log.farm("芭芭农场📋联动[未下发]今日跳过");
                Status.flagToday(FLAG_DONE);
                return;
            }
            if (STATUS_RECEIVED.equals(task.status)) {
                Status.flagToday(FLAG_DONE);
                return;
            }
            if (!TASK_TYPE.equals(task.taskId)) {
                Status.flagToday(FLAG_DONE);
                return;
            }

            if (STATUS_TODO.equals(task.status)) {
                if (reserveLastWatering) {
                    Log.farm("芭芭农场💩施肥[219保留][本轮让路]");
                    return;
                }
                if (!spreadOnce()) {
                    return;
                }
                OrchardRequestGate.pause(RandomUtil.delay());
                task = queryTask();
                if (task == null) {
                    return;
                }
            }
            if (STATUS_FINISHED.equals(task.status)) {
                claim();
            }
        } catch (Throwable t) {
            Log.i(TAG, "互通美食执行异常: " + t);
        }
    }

    private static CuisineTask queryTask() {
        JSONObject jo = MessageUtil.newJSONObject(AntOrchardRpcCall.orchardLazyIndexForCuisine());
        if (jo == null || !Boolean.TRUE.equals(MessageUtil.checkResultCode(TAG, jo))) {
            return null;
        }
        JSONObject rights = jo.optJSONObject("rightsSendTask");
        if (rights == null) {
            return null;
        }
        CuisineTask task = new CuisineTask();
        task.status = rights.optString("taskStatus", "");
        task.taskId = rights.optString("taskId", "");
        return task;
    }

    private static boolean spreadOnce() {
        JSONObject jo = MessageUtil.newJSONObject(
                AntOrchardRpcCall.spreadManureForCuisine(readWua()));
        if (jo == null) {
            Log.i(TAG, "施肥无返回，留待下轮");
            return false;
        }
        if (Boolean.TRUE.equals(MessageUtil.checkResultCode(TAG, jo))) {
            Log.farm("芭芭农场💩施肥[600g]");
            return true;
        }
        String desc = jo.optString("resultDesc", jo.optString("desc", ""));
        if (desc.contains("次数已经用完") || desc.contains("次数用完")) {
            Log.farm("芭芭农场💩施肥[次数用尽]");
            Status.flagToday(FLAG_DONE);
        } else {
            Log.farm("芭芭农场💩施肥未成功[" + desc + "], 留待下轮");
        }
        return false;
    }

    private static void claim() {
        JSONObject jo = MessageUtil.newJSONObject(
                AntOrchardRpcCall.receiveTaskAward(TASK_SCENE, TASK_TYPE));
        if (jo == null) {
            Log.i(TAG, "领取美食无返回，留待下轮");
            return;
        }
        int count = jo.optInt("incAwardCount", 1);
        if (Boolean.TRUE.equals(MessageUtil.checkSuccess(TAG, jo)) || count > 0) {
            Log.farm("芭芭农场🎁领取[" + parseFoodName(jo) + "]" + count + "份");
            Status.flagToday(FLAG_DONE);
        } else {
            Log.farm("芭芭农场🎁领取未成功[" + jo.optString("desc", "") + "], 留待下轮");
        }
    }

    private static String parseFoodName(JSONObject award) {
        String data = award.optString("returnData", "");
        if (data.isEmpty()) {
            return "美食";
        }
        try {
            JSONObject outer = new JSONObject(data);
            String inner = outer.optString("PROVIDE_RIGHTS_NEW", "");
            if (!inner.isEmpty()) {
                if (inner.startsWith("\"") && inner.endsWith("\"")) {
                    inner = inner.substring(1, inner.length() - 1);
                }
                String food = new JSONObject(inner.replace("\\\"", "\"")).optString("foodType", "");
                if (!food.isEmpty()) {
                    return food;
                }
            }
        } catch (Throwable ignored) {
        }
        return "美食";
    }

    private static String readWua() {
        try {
            String content = FileUtil.readFromFile(FileUtil.getWuaFile());
            if (content == null || content.trim().isEmpty()) {
                return "";
            }
            String[] lines = content.split("\n");
            for (String line : lines) {
                if (OrchardRequestGate.isStopped()) {
                    break;
                }
                if (!line.trim().isEmpty()) {
                    return line.trim();
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static final class CuisineTask {
        String status;
        String taskId;
    }
}