/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Sesame-GR (Dragon813)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.antBookRead;

import org.json.JSONArray;
import org.json.JSONObject;
import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.data.RuntimeInfo;
import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.model.task.antForest.ReadForestTask;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.RandomUtil;
import io.github.daqinshihuang.sesame.util.Statistics;
import io.github.daqinshihuang.sesame.util.StringUtil;

public class AntBookRead extends ModelTask {
    private static final String TAG = AntBookRead.class.getSimpleName();

    /** 无纸阅读：读免费书攒森林能量，当日满额后停止 */
    private BooleanModelField readForest;
    /** 读书听书官方小程序的阅读时长、任务领奖与宝箱 */
    private BooleanModelField bookRead;

    @Override
    public String getName() {
        return "读书听书";
    }

    @Override
    public ModelGroup getGroup() {
        // 无纸阅读与官方读书听书任务合并在同一个配置小节，仍可独立开关
        return ModelGroup.FOREST;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(readForest = new BooleanModelField("readForest", "无纸阅读 | 森林能量", false));
        modelFields.addField(bookRead = new BooleanModelField("bookRead", "读书听书 | 自动任务", false));
        return modelFields;
    }

    @Override
    public Boolean check() {
        boolean forestRead = Boolean.TRUE.equals(readForest.getValue());
        boolean autoTask = Boolean.TRUE.equals(bookRead.getValue());
        if ((!forestRead && !autoTask) || TaskCommon.IS_ENERGY_TIME || !TaskCommon.IS_AFTER_8AM) {
            return false;
        }
        if (forestRead) {
            return true;
        }
        long executeTime = RuntimeInfo.getInstance().getLong("antBookRead", 0);
        return System.currentTimeMillis() - executeTime >= 21600000;
    }

    @Override
    public void run() {
        // 每轮重置请求闸门（节拍/同 key 计数/熔断）并对齐当日预算
        BookReadRequestGate.beginRound();
        long now = System.currentTimeMillis();
        long executeTime = RuntimeInfo.getInstance().getLong("antBookRead", 0);
        if (Boolean.TRUE.equals(bookRead.getValue()) && now - executeTime >= 21600000) {
            boolean finished = false;
            try {
                queryTaskCenterPage();
                if (!checkStopped("任务中心")) {
                    queryTask();
                }
                if (!checkStopped("任务列表")) {
                    queryTreasureBox();
                }
                // 只有整条链路跑完才记时间戳：原先把 put 放在最前面，
                // 一旦请求熔断或抛异常也要空等 6 小时才重试，表现为「读书听书一整天都不做任务」
                finished = !BookReadRequestGate.isStopped();
            } catch (Throwable t) {
                Log.err(TAG, "start.run err:", t);
            }
            if (finished) {
                RuntimeInfo.getInstance().put("antBookRead", now);
            } else {
                Log.record(TAG + "本轮任务未跑完（熔断或异常），不记 6 小时节流，下轮重试");
            }
        }
        if (Boolean.TRUE.equals(readForest.getValue())) {
            ReadForestTask.execute();
        }
    }

    /** 步骤入口检查闸门是否已熔断；已熔断记录阶段并让本轮提前收尾。 */
    private static boolean checkStopped(String stage) {
        if (!BookReadRequestGate.isStopped()) {
            return false;
        }
        Log.record("读书听书⏹️[" + stage + "]请求已熔断提前结束：" + BookReadRequestGate.stopDetail());
        return true;
    }

    private static void queryTaskCenterPage() {
        if (BookReadRequestGate.isStopped()) {
            return;
        }
        try {
            String s = AntBookReadRpcCall.queryTaskCenterPage();
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.getJSONObject("data");
                String todayPlayDurationText = data.getJSONObject("benefitAggBlock").getString("todayPlayDurationText");
                int PlayDuration = Integer.parseInt(StringUtil.getSubString(todayPlayDurationText, "今日听读时长", "分钟"));
                if (PlayDuration < 450) {
                    jo = new JSONObject(AntBookReadRpcCall.queryHomePage());
                    if (jo.optBoolean("success")) {
                        // 首页偶发不下发 dynamicCardList（活动下线/风控），缺字段直接跳过本轮
                        JSONObject homeData = jo.optJSONObject("data");
                        JSONArray dynamicCardList = homeData != null ? homeData.optJSONArray("dynamicCardList") : null;
                        JSONObject firstCard = dynamicCardList != null && dynamicCardList.length() > 0
                                ? dynamicCardList.optJSONObject(0) : null;
                        JSONObject cardData = firstCard != null ? firstCard.optJSONObject("data") : null;
                        JSONArray bookList = cardData != null ? cardData.optJSONArray("bookList") : null;
                        if (bookList == null || bookList.length() == 0) {
                            return;
                        }
                        int bookListLength = bookList.length();
                        int postion = RandomUtil.nextInt(0, bookListLength - 1);
                        JSONObject book = bookList.getJSONObject(postion);
                        String bookId = book.getString("bookId");
                        jo = new JSONObject(AntBookReadRpcCall.queryReaderContent(bookId));
                        if (jo.optBoolean("success")) {
                            String nextChapterId = jo.getJSONObject("data").getString("nextChapterId");
                            String name = jo.getJSONObject("data").getJSONObject("readerHomePageVO").getString("name");
                            int lastEnergy = 0;
                            for (int i = 0; i < 17; i++) {
                                if (BookReadRequestGate.isStopped()) {
                                    break;
                                }
                                int energy = 0;
                                jo = new JSONObject(AntBookReadRpcCall.syncUserReadInfo(bookId, nextChapterId));
                                if (jo.optBoolean("success")) {
                                    jo = new JSONObject(AntBookReadRpcCall.queryReaderForestEnergyInfo(bookId));
                                    if (jo.optBoolean("success")) {
                                        String tips = jo.getJSONObject("data").getString("tips");
                                        if (tips.contains("已得")) {
                                            energy = Integer.parseInt(StringUtil.getSubString(tips, "已得", "g"));
                                        }
                                        Log.forest("阅读书籍📚[" + name + "]#累计能量" + energy + "g");
                                        if (energy > lastEnergy) {
                                            Statistics.addData(Statistics.DataType.COLLECTED, energy - lastEnergy);
                                            lastEnergy = energy;
                                        }
                                    }
                                }
                                if (energy >= 150) {
                                    break;
                                } else {
                                    BookReadRequestGate.pause(1500L);
                                }
                            }
                        }
                    }
                }
            } else {
                String resultDesc = jo.optString("resultDesc", "");
                if (!resultDesc.isEmpty()) {
                    Log.record(resultDesc);
                }
                Log.i(s);
            }
        } catch (Throwable t) {
            Log.err(TAG, "queryTaskCenterPage err:", t);
        }
    }

    private static void queryTask() {
        if (BookReadRequestGate.isStopped()) {
            return;
        }
        boolean doubleCheck = false;
        try {
            String s = AntBookReadRpcCall.queryTaskCenterPage();
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.getJSONObject("data");
                JSONArray userTaskGroupList = data.getJSONObject("userTaskListModuleVO")
                        .getJSONArray("userTaskGroupList");
                for (int i = 0; i < userTaskGroupList.length(); i++) {
                    if (BookReadRequestGate.isStopped()) {
                        break;
                    }
                    jo = userTaskGroupList.getJSONObject(i);
                    JSONArray userTaskList = jo.getJSONArray("userTaskList");
                    for (int j = 0; j < userTaskList.length(); j++) {
                        if (BookReadRequestGate.isStopped()) {
                            break;
                        }
                        JSONObject taskInfo = userTaskList.getJSONObject(j);
                        String taskStatus = taskInfo.getString("taskStatus");
                        String taskType = taskInfo.getString("taskType");
                        String title = taskInfo.getString("title");
                        if ("TO_RECEIVE".equals(taskStatus)) {
                            if ("READ_MULTISTAGE".equals(taskType)) {
                                JSONArray multiSubTaskList = taskInfo.getJSONArray("multiSubTaskList");
                                for (int k = 0; k < multiSubTaskList.length(); k++) {
                                    if (BookReadRequestGate.isStopped()) {
                                        break;
                                    }
                                    taskInfo = multiSubTaskList.getJSONObject(k);
                                    taskStatus = taskInfo.getString("taskStatus");
                                    if ("TO_RECEIVE".equals(taskStatus)) {
                                        String taskId = taskInfo.getString("taskId");
                                        collectTaskPrize(taskId, taskType, title);
                                    }
                                }
                            } else {
                                String taskId = taskInfo.getString("taskId");
                                collectTaskPrize(taskId, taskType, title);
                            }
                        } else if ("NOT_DONE".equals(taskStatus)) {
                            if ("AD_VIDEO_TASK".equals(taskType)) {
                                String taskId = taskInfo.getString("taskId");
                                for (int m = 0; m < 5; m++) {
                                    if (BookReadRequestGate.isStopped()) {
                                        break;
                                    }
                                    taskFinish(taskId, taskType);
                                    BookReadRequestGate.pause(1500L);
                                    collectTaskPrize(taskId, taskType, title);
                                    BookReadRequestGate.pause(1500L);
                                }
                            } else if ("FOLLOW_UP".equals(taskType) || "JUMP".equals(taskType)) {
                                String taskId = taskInfo.getString("taskId");
                                taskFinish(taskId, taskType);
                                doubleCheck = true;
                            }
                        }
                    }
                }
                if (doubleCheck && !BookReadRequestGate.isStopped())
                    queryTask();
            } else {
                String resultDesc = jo.optString("resultDesc", "");
                if (!resultDesc.isEmpty()) {
                    Log.record(resultDesc);
                }
                Log.i(s);
            }
        } catch (Throwable t) {
            Log.err(TAG, "queryTask err:", t);
        }
    }

    private static void collectTaskPrize(String taskId, String taskType, String name) {
        if (BookReadRequestGate.isStopped()) {
            return;
        }
        try {
            String s = AntBookReadRpcCall.collectTaskPrize(taskId, taskType);
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.optJSONObject("data");
                if (data != null) {
                    int coinNum = data.optInt("coinNum");
                    Log.other("阅读任务📖[" + name + "]#" + coinNum);
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "collectTaskPrize err:", t);
        }
    }

    private static void taskFinish(String taskId, String taskType) {
        if (BookReadRequestGate.isStopped()) {
            return;
        }
        try {
            String s = AntBookReadRpcCall.taskFinish(taskId, taskType);
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {

            }
        } catch (Throwable t) {
            Log.err(TAG, "taskFinish err:", t);
        }
    }

    private static void queryTreasureBox() {
        if (BookReadRequestGate.isStopped()) {
            return;
        }
        try {
            String s = AntBookReadRpcCall.queryTreasureBox();
            JSONObject jo = new JSONObject(s);
            if (jo.optBoolean("success")) {
                JSONObject data = jo.optJSONObject("data");
                JSONObject treasureBoxVo = data != null ? data.optJSONObject("treasureBoxVo") : null;
                if (treasureBoxVo == null) {
                    // 无宝箱数据（活动未开放/风控）直接跳过
                    return;
                }
                if (treasureBoxVo.has("countdown"))
                    return;
                String status = treasureBoxVo.optString("status", "");
                if ("CAN_OPEN".equals(status) && !BookReadRequestGate.isStopped()) {
                    jo = new JSONObject(AntBookReadRpcCall.openTreasureBox());
                    JSONObject openData = jo.optJSONObject("data");
                    if (jo.optBoolean("success") && openData != null) {
                        int coinNum = openData.optInt("coinNum");
                        Log.other("阅读任务📖[打开宝箱]#" + coinNum);
                    }
                }
            }
        } catch (Throwable t) {
            Log.err(TAG, "queryTreasureBox err:", t);
        }
    }
}
