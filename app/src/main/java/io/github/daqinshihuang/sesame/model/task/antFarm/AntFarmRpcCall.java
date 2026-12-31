package io.github.daqinshihuang.sesame.model.task.antFarm;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Random;
import java.util.UUID;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.base.TaskAlternative;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.RandomUtil;
import io.github.daqinshihuang.sesame.util.StringUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

public class AntFarmRpcCall {
    public static final String VERSION = "1.8.2302070202.46";

    public static String enterFarm(String userId) {
        String args = "[{\"queryLastRecordNum\":true,\"recall\":false,\"requestType\":\"NORMAL\"," + "\"sceneCode" + "\":\"ANTFARM\",\"source\":\"H5\",\"userId\":\"" + userId + "\"}]";
        return call("com.alipay.antfarm.enterFarm", args, userId);
    }

    public static String enterFarm(String farmId, String userId) {
        String shareUniqueId = System.currentTimeMillis() + "_" + userId;
        return call("com.alipay.antfarm.enterFarm", "[{\"animalId\":\"\",\"bizCode\":\"\",\"farmId\":\"" + farmId + "\",\"gotoneScene\":\"\",\"gotoneTemplateId\":\"\"," +
            "\"groupId\":\"\",\"growthExtInfo\":\"\",\"inviteUserId\":\"\",\"masterFarmId\":\"\",\"queryLastRecordNum\":true,\"recall\":false," +
            "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"shareId\":\"\",\"shareUniqueId\":\"" + shareUniqueId + "\"," +
            "\"source\":\"ANTFOREST\",\"starFarmId\":\"\",\"subBizCode\":\"\",\"touchRecordId\":\"\"," +
            "\"userId\":\"" + userId + "\",\"version\":\"" + VERSION + "\"}]", farmId + "|" + userId);
    }

    /** 指定 source 进园（如庄园气泡的 ZHUANGYUAN_QIPAO_GJSL 下拉起联动任务） */
    public static String enterFarmBySource(String userId, String source) {
        String shareUniqueId = System.currentTimeMillis() + "_" + userId;
        return call("com.alipay.antfarm.enterFarm", "[{\"animalId\":\"\",\"bizCode\":\"\",\"farmId\":\"\",\"gotoneScene\":\"\",\"gotoneTemplateId\":\"\"," +
            "\"groupId\":\"\",\"growthExtInfo\":\"\",\"inviteUserId\":\"\",\"masterFarmId\":\"\",\"queryLastRecordNum\":true,\"recall\":false," +
            "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"shareId\":\"\",\"shareUniqueId\":\"" + shareUniqueId + "\"," +
            "\"source\":\"" + (source == null ? "" : source) + "\",\"starFarmId\":\"\",\"subBizCode\":\"\",\"touchRecordId\":\"\"," +
            "\"userId\":\"" + userId + "\",\"version\":\"" + VERSION + "\"}]", userId + "|" + source);
    }

    // 一起拿小鸡饲料
    public static String letsGetChickenFeedTogether() {
        String args1 = "[{\"needHasInviteUserByCycle\":\"true\",\"requestType\":\"RPC\"," + "\"sceneCode" + "\":\"ANTFARM_P2P\",\"source\":\"ANTFARM\",\"startIndex\":0," + "\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antiep.canInvitePersonListP2P", args1, "");
    }

    // 赠送饲料
    public static String giftOfFeed(String bizTraceId, String userId) {
        String args1 = "[{\"beInvitedUserId\":\"" + userId + "\",\"bizTraceId\":\"" + bizTraceId + "\",\"requestType" + "\":\"RPC\",\"sceneCode\":\"ANTFARM_P2P\"," + "\"source\":\"ANTFARM\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antiep.inviteP2P", args1, bizTraceId + "|" + userId);
    }

    public static String syncAnimalStatus(String farmId) {
        String args1 = "[{\"farmId\":\"" + farmId + "\",\"operType\":\"FEEDSYNC\",\"queryFoodStockInfo\":false," + "\"recall\":false,\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"," + "\"userId\":\"" + farmId2UserId(farmId) + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.syncAnimalStatus", args1, farmId);
    }

    public static String sleep() {
        String args1 = "[{\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"LOVECABIN\"," + "\"version" + "\":\"unknown\"}]";
        return call("com.alipay.antfarm.sleep", args1, "");
    }

    public static String wakeUp() {
        String args1 = "[{\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"LOVECABIN\"," + "\"version" + "\":\"unknown\"}]";
        return call("com.alipay.antfarm.wakeUp", args1, "");
    }

    public static String queryLoveCabin(String userId) {
        String args = "[{\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"LOVECABIN\",\"userId\":\"" + userId + "\"}]";
        //        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"ENTERFARM\",
        //        \"userId\":\"" + userId + "\"}]";
        return call("com.alipay.antfarm.queryLoveCabin", args, userId);
    }

    public static String rewardFriend(String consistencyKey, String friendId, String productNum, String time) {
        String args1 = "[{\"canMock\":true,\"consistencyKey\":\"" + consistencyKey + "\",\"friendId\":\"" + friendId + "\"," + "\"operType\":\"1\",\"productNum\":" + productNum + ",\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"time\":" + time + ",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.rewardFriend", args1, friendId + "|" + consistencyKey);
    }

    public static String recallAnimal(String animalId, String currentFarmId, String masterFarmId) {
        String args1 = "[{\"animalId\":\"" + animalId + "\",\"currentFarmId\":\"" + currentFarmId + "\"," + "\"masterFarmId\":\"" + masterFarmId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.recallAnimal", args1, animalId);
    }

    public static String orchardRecallAnimal(String animalId, String userId) {
        String args1 = "[{\"animalId\":\"" + animalId + "\",\"orchardUserId\":\"" + userId + "\",\"requestType" + "\":\"NORMAL\",\"sceneCode\":\"ORCHARD\",\"source\":\"zhuangyuan_zhaohuixiaoji\",\"version\":\"0.1" + ".2403061630.6\"}]";
        return call("com.alipay.antorchard.recallAnimal", args1, animalId);
    }

    public static String sendBackAnimal(String sendType, String animalId, String currentFarmId, String masterFarmId) {
        String args1 = "[{\"animalId\":\"" + animalId + "\",\"currentFarmId\":\"" + currentFarmId + "\"," + "\"masterFarmId\":\"" + masterFarmId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"sendType\":\"" + sendType + "\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.sendBackAnimal", args1, animalId);
    }

    /** 遣返自家农场的 NPC（与偷吃小鸡共用 RPC，参数不同）；{@code receiveNPCReward=true} 顺带领奖 */
    public static String sendBackNpcAnimal(String animalId, String currentFarmId, String masterFarmId, boolean receiveNPCReward) {
        String args1 = "[{\"animalId\":\"" + animalId + "\",\"currentFarmId\":\"" + currentFarmId + "\"," + "\"masterFarmId\":\"" + masterFarmId + "\",\"receiveNPCReward\":" + receiveNPCReward + ",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"sendType\":\"NORMAL\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.sendBackAnimal", args1, animalId);
    }

    public static String harvestProduce(String farmId) {
        String args1 = "[{\"canMock\":true,\"farmId\":\"" + farmId + "\",\"giftType\":\"\"," + "\"requestType" + "\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.harvestProduce", args1, farmId);
    }

    public static String getCharityAccount(String userId) {
        String args = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"userId\":\"" + userId + "\",\"version\":\"unknown\"}]";
        return call("com.alipay.antfarm.getCharityAccount", args, userId);
    }

    public static String listActivityInfo() {
        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.listActivityInfo", args1, "");
    }

    public static String getProjectInfo(String projectId) {
        String args = "[{\"activityId\":\"\",\"projectId\":\"" + projectId + "\",\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"ANTFARM\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.getProjectInfo", args, projectId);
    }

    public static String donation(String activityId, int donationAmount) {
        String args1 = "[{\"activityId\":\"" + activityId + "\",\"donationAmount\":" + donationAmount + "," + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.donation", args1, activityId);
    }

    /**
     * 爱心鸡结号(S2)捐蛋：真实接口使用 projectId（非 activityId），并带 cele:1。
     */
    public static String donationCompetition(String projectId, int donationAmount) {
        String args1 = "[{\"cele\":1,\"donationAmount\":" + donationAmount + ",\"projectId\":\"" + projectId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.donation", args1, projectId);
    }

    /**
     * 自营项目（SOLDBY）捐蛋：必须带 batchId/projectId/targetId，否则服务端返回
     * 「捐赠的是自营项目但是没有指定标的物」。
     */
    public static String donation(String activityId, int donationAmount, String batchId,
                                  String projectId, String targetId) throws JSONException {
        JSONObject args = new JSONObject();
        args.put("activityId", activityId);
        args.put("batchId", batchId);
        args.put("bizCode", "undefined");
        args.put("businessCoinType", "BENE_SCORE");
        args.put("cele", 1);
        args.put("donationAmount", donationAmount);
        args.put("projectId", projectId);
        args.put("requestType", "NORMAL");
        args.put("sceneCode", "ANTFARM");
        args.put("source", "ANTFARM");
        args.put("subBizCode", "undefined");
        args.put("targetId", targetId);
        args.put("userToken", "");
        args.put("version", VERSION);
        return call("com.alipay.antfarm.donation", new JSONArray().put(args).toString(), activityId + "|" + projectId);
    }

    /** 自营项目可捐标的物（batchId/targetId）。 */
    public static String getSoldByProjectInfo(String projectId) {
        String args = "[{\"projectId\":\"" + projectId + "\",\"requestType\":\"NORMAL\","
                + "\"sceneCode\":\"ANTFARM\",\"source\":\"ANTFARM\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.getSoldByProjectInfo", args, projectId);
    }

    public static String listFarmTask() {
        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.listFarmTask", args1, "");
    }

    /** 按场景码查询 NPC 任务列表：不同 NPC 用不同 {@code taskSceneCode}，不能复用无参版本。 */
    public static String listNpcFarmTask(String taskSceneCode) {
        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskSceneCode\":\"" + taskSceneCode + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.listFarmTask", args1, taskSceneCode);
    }

    public static String getAnswerInfo() {
        String args1 = "[{\"answerSource\":\"foodTask\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.getAnswerInfo", args1, "");
    }

    public static String answerQuestion(String quesId, int answer) {
        String args1 = "[{\"answers\":\"[{\\\"questionId\\\":\\\"" + quesId + "\\\",\\\"answers\\\":[" + answer + "]}]\",\"bizkey\":\"ANSWER\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"," + "\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.doFarmTask", args1, quesId);
    }

    //String outBizNo = taskType + "_" + RandomUtil.nextDouble();
    //{"bizKey":"IP_EXCHANGE_TASK","requestType":"RPC","sceneCode":"ANTFARM","source":"antfarm_villa","taskSceneCode":"ANTFARM_IP_DRAW_TASK"}

    //{"bizKey":"ccl_rongrongxiaoji","requestType":"RPC","sceneCode":"ANTFARM","source":"antfarm_villa","taskSceneCode":"ANTFARM_DAILY_DRAW_TASK"}
    public static String doFarmTask(String bizKey, String taskSceneCode) {
        // 另一种实现方案 payload 只剩一份实现，见 TaskAlternative.request（version 沿用本模块的 VERSION）；
        // TaskAlternative 是跨模块共享实现，这里在调用点套上庄园闸门（预算/节拍/同 key 上限/熔断）。
        String api = "com.alipay.antfarm.doFarmTask";
        if (!FarmRequestGate.allow(requestKey(api, bizKey), categoryOf(api, taskSceneCode))) {
            return "{}";
        }
        String resp;
        try {
            resp = TaskAlternative.request(bizKey, taskSceneCode, VERSION);
        } catch (Throwable t) {
            FarmRequestGate.recordFailure();
            Log.record("蚂蚁庄园 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            FarmRequestGate.sleep();
            return "{}";
        }
        FarmRequestGate.record(resp);
        FarmRequestGate.sleep();
        return resp;
    }

    /**
     * 家庭任务专用：单次尝试（tryCount=1），避免 RPC 桥超时后长时间阻塞整个家庭任务循环。
     * <p>家庭任务循环里对每个任务自己控制重试与间隔，不走默认的 3 次重试。
     */
    public static String doFamilyFarmTask(String bizKey) {
        String args1 = "[{\"bizKey\":\"" + bizKey + "\",\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskSceneCode\":\"ANTFARM_FAMILY_TASK\",\"version\":\"" + VERSION + "\"}]";
        return callOnce("com.alipay.antfarm.doFarmTask", args1, bizKey);
    }

    //{"bizKey":"SHH_liyunrui","requestType":"NORMAL","sceneCode":"ANTFARM","source":"H5","version":"1.8.2302070202.46"}]}
    public static String doFarmTask(String bizKey) {
        if (TaskAlternative.isTransactionTask(bizKey)) {
            Log.i("⏭️跳过交易/履约类任务#bizKey=" + bizKey + "，不自动申报");
            return "{}";
        }
        String args1 = "[{\"bizKey\":\""+bizKey+"\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]";
        return call("com.alipay.antfarm.doFarmTask", args1, bizKey);
    }

    public static String finishTask(String taskType, String sceneCode) {
        StringBuilder randomStr = new StringBuilder(8);
        String RANDOM_CHAR_POOL = "0123456789abcdef";
        Random RANDOM = new Random();
        for (int i = 0; i < 8; i++) {
            randomStr.append(RANDOM_CHAR_POOL.charAt(RANDOM.nextInt(RANDOM_CHAR_POOL.length())));
        }
        String outBizNo = taskType + "_" + System.currentTimeMillis() + "_" + randomStr;
        //{"outBizNo":"IP_SHANGYEHUA_TASK_1764696782007_f5c68d4d","requestType":"RPC","sceneCode":"ANTFARM_IP_DRAW_TASK","source":"ADBASICLIB","taskType":"IP_SHANGYEHUA_TASK"}
        String args1 = "[{\"outBizNo\":\"" + outBizNo + "\",\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"ADBASICLIB\",\"taskType\":\"" + taskType + "\"}]";
        return call("com.alipay.antiep.finishTask", args1, taskType);
    }

    public static String receiveFarmTaskAward(String taskId) {
        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskId\":\"" + taskId + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.receiveFarmTaskAward", args1, taskId);
    }

    /** 领取 NPC 任务奖励：需要任务所属场景码与奖励类型（NPC 场景为 NPC_ANIMAL_FOOD）。 */
    public static String receiveNpcTaskAward(String taskId, String taskSceneCode, String awardType) {
        String args1 = "[{\"awardType\":\"" + awardType + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"," + "\"taskId\":\"" + taskId + "\",\"taskSceneCode\":\"" + taskSceneCode + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.receiveFarmTaskAward", args1, taskId);
    }

    public static String queryOptionalPlay() {
        String args1 = "[{\"bizType\":\"ANTFARM\",\"commonDegradeFilterRequest\":{\"appMode\":\"normal\",\"deviceLevel\":\"high\",\"initialized\":true,\"platform\":\"Android\",\"unityDeviceLevel\":\"high\"},\"playTypeList\":[\"TASK_TRIGGER\",\"TOP_UP_COUPON\"],\"recentAppRecordList\":[],\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM_COMMON\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.charitygamecenter.queryOptionalPlay", args1, "");
    }

    public static String receiveTaskAwardantfarm(int awardCountForReceive, String sceneCode, String taskType) {
        String args1 = "[{\"awardCountForReceive\":" + awardCountForReceive + ",\"ignoreLimit\":true,\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"antfarm\",\"taskType\":\"" + taskType + "\"}]";
        return call("com.alipay.antieptask.receiveTaskAwardantfarm", args1, taskType + "|" + sceneCode);
    }

    public static String listToolTaskDetails() {
        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.listToolTaskDetails", args1, "");
    }

    public static String receiveToolTaskReward(String rewardType, int rewardCount, String taskType) {
        String args1 = "[{\"ignoreLimit\":false,\"requestType\":\"NORMAL\",\"rewardCount\":" + rewardCount + "," + "\"rewardType\":\"" + rewardType + "\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskType\":\"" + taskType + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.receiveToolTaskReward", args1, rewardType + "|" + taskType);
    }

    public static String feedAnimal(String farmId) {
        String args1 = "[{\"animalType\":\"CHICK\",\"canMock\":true,\"farmId\":\"" + farmId + "\",\"requestType" + "\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.feedAnimal", args1, farmId);
    }

    public static String listFarmTool() {
        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.listFarmTool", args1, "");
    }

    public static String useFarmTool(String targetFarmId, String toolId, String toolType) {
        String args1 = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"targetFarmId\":\"" + targetFarmId + "\",\"toolId\":\"" + toolId + "\",\"toolType\":\"" + toolType + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.useFarmTool", args1, toolId + "|" + targetFarmId);
    }

    public static String rankingList(int pageStartSum) {
        String args1 = "[{\"pageSize\":20,\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"," + "\"startNum\":" + pageStartSum + ",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.rankingList", args1, String.valueOf(pageStartSum));
    }

    public static String notifyFriend(String animalId, String notifiedFarmId) {
        String args1 = "[{\"animalId\":\"" + animalId + "\",\"animalType\":\"CHICK\",\"canBeGuest\":true," + "\"notifiedFarmId\":\"" + notifiedFarmId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.notifyFriend", args1, animalId);
    }

    public static String feedFriendAnimal(String friendFarmId) {
        String args = "[{\"friendFarmId\":\"" + friendFarmId + "\",\"requestType\":\"NORMAL\"," + "\"sceneCode" + "\":\"ANTFARM\",\"source\":\"chInfo_ch_appcollect__chsub_my-recentlyUsed\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.feedFriendAnimal", args, friendFarmId);
    }

    public static String feedFriendAnimal(String friendFarmId, String groupId) {
        if (StringUtil.isEmpty(groupId)) {
            return feedFriendAnimal(friendFarmId);
        }
        String args = "[{\"friendFarmId\":\"" + friendFarmId + "\",\"groupId\":\"" + groupId + "\",\"requestType" + "\":\"NORMAL\",\"sceneCode\":\"ChickFamily\",\"source\":\"H5\",\"spaceType\":\"ChickFamily\"}]";
        return call("com.alipay.antfarm.feedFriendAnimal", args, friendFarmId);
    }

    public static String farmId2UserId(String farmId) {
        int l = farmId.length() / 2;
        return farmId.substring(l);
    }

    public static String collectManurePot(String manurePotNO) {
        return call("com.alipay.antfarm.collectManurePot", "[{\"manurePotNOs\":\"" + manurePotNO + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", manurePotNO);
    }

    public static String sign() {
        return call("com.alipay.antfarm.sign", "[{\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String initFarmGame(String gameType) {
        if ("flyGame".equals(gameType)) {
            return call("com.alipay.antfarm.initFarmGame", "[{\"gameType\":\"flyGame\"," + "\"requestType\":\"RPC\",\"sceneCode\":\"FLAYGAME\"," + "\"source\":\"FARM_game_yundongfly\"," + "\"toolTypes\":\"ACCELERATETOOL,SHARETOOL,NONE\",\"version\":\"\"}]", gameType);
        }
        return call("com.alipay.antfarm.initFarmGame", "[{\"gameType\":\"" + gameType + "\"," + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"toolTypes\":\"STEALTOOL," + "ACCELERATETOOL,SHARETOOL\"}]", gameType);
    }

    public static int RandomScore(String str) {
        if ("starGame".equals(str)) {
            return RandomUtil.nextInt(300, 400);
        } else if ("jumpGame".equals(str)) {
            return RandomUtil.nextInt(250, 270) * 10;
        } else if ("flyGame".equals(str)) {
            return RandomUtil.nextInt(4000, 8000);
        } else if ("hitGame".equals(str)) {
            return RandomUtil.nextInt(80, 120);
        } else {
            return 210;
        }
    }

    public static String recordFarmGame(String gameType) {
        String uuid = RandomUtil.shortUuid();
        String md5String = getMD5(uuid);
        int score = RandomScore(gameType);
        if ("flyGame".equals(gameType)) {
            int foodCount = score / 50;
            return call("com.alipay.antfarm.recordFarmGame", "[{\"foodCount\":" + foodCount + ",\"gameType\":\"flyGame\",\"md5\":\"" + md5String + "\"," + "\"requestType\":\"RPC\",\"sceneCode\":\"FLAYGAME\",\"score\":" + score + ",\"source" + "\":\"ANTFARM\"," + "\"toolTypes\":\"ACCELERATETOOL,SHARETOOL,NONE\",\"uuid\":\"" + uuid + "\",\"version\":\"\"}]", gameType);
        }
        return call("com.alipay.antfarm.recordFarmGame", "[{\"gameType\":\"" + gameType + "\",\"md5\":\"" + md5String + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"score\":" + score + ",\"source\":\"H5\",\"toolTypes\":\"STEALTOOL,ACCELERATETOOL,SHARETOOL\"," + "\"uuid\":\"" + uuid + "\"}]", gameType);
    }


    public static String getMD5(String password) {
        try {
            // 得到一个信息摘要器
            MessageDigest digest = MessageDigest.getInstance("md5");
            byte[] result = digest.digest(password.getBytes());
            StringBuilder buffer = new StringBuilder();
            // 把没一个byte 做一个与运算 0xff;
            for (byte b : result) {
                // 与运算
                int number = b & 0xff;// 加盐
                String str = Integer.toHexString(number);
                if (str.length() == 1) {
                    buffer.append("0");
                }
                buffer.append(str);
            }

            // 标准的md5加密后的结果
            return buffer.toString();
        } catch (NoSuchAlgorithmException e) {
            Log.err("AntFarmRpcCall#md5", "MD5 算法不可用:", e);
            return "";
        }
    }

    /* 小鸡厨房 */

    public static String enterKitchen(String userId) {
        return call("com.alipay.antfarm.enterKitchen", "[{\"requestType\":\"RPC\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"antfarmzuofanrw\",\"userId\":\"" + userId + "\",\"version" + "\":\"unknown\"}]", userId);
    }

    /**
     * 小鸡厨房零食机：消耗饲料制作面包。
     * 检测开启字段为 enterKitchen 响应的 snackMachineInfo.enabled，单片消耗 snackMachineInfo.costFood(默认90g)。
     *
     * @param count 制作面包片数
     */
    public static String makeSnack(int count) {
        return call("com.alipay.antfarm.makeSnack", "[{\"count\":" + count + ",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", String.valueOf(count));
    }

    public static String collectDailyFoodMaterial(int dailyFoodMaterialAmount) {
        return call("com.alipay.antfarm.collectDailyFoodMaterial", "[{\"collectDailyFoodMaterialAmount\":" + dailyFoodMaterialAmount + ",\"requestType\":\"RPC\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"antfarmzuofanrw\",\"version\":\"unknown\"}]", String.valueOf(dailyFoodMaterialAmount));
    }

    public static String queryFoodMaterialPack() {
        return call("com.alipay.antfarm.queryFoodMaterialPack", "[{\"requestType\":\"RPC\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"kitchen\"," + "\"version" + "\":\"unknown\"}]", "");
    }

    public static String collectDailyLimitedFoodMaterial(int dailyLimitedFoodMaterialAmount) {
        return call("com.alipay.antfarm.collectDailyLimitedFoodMaterial", "[{\"collectDailyLimitedFoodMaterialAmount\":" + dailyLimitedFoodMaterialAmount + ",\"requestType" + "\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"kitchen\",\"version\":\"unknown\"}]", String.valueOf(dailyLimitedFoodMaterialAmount));
    }

    public static String farmFoodMaterialCollect() {
        return call("com.alipay.antorchard.farmFoodMaterialCollect", "[{\"collect\":true," + "\"requestType\":\"RPC\",\"sceneCode\":\"ORCHARD\",\"source\":\"VILLA\"," + "\"version\":\"unknown\"}]", "");
    }

    public static String cook(String userId) {
        return call("com.alipay.antfarm.cook", "[{\"requestType\":\"RPC\"," + "\"sceneCode" + "\":\"ANTFARM\",\"source\":\"antfarmzuofanrw\"," + "\"userId\":\"" + userId + "\",\"version" + "\":\"unknown\"}]", userId);
    }

    /**
     * 使用美食喂鸡。
     * <p>厨房赛季菜必须带上 {@code cuisineType}（如 AI_KITCHEN）与 {@code resultLevel}（菜品评级，如 BAD）：
     * 服务端靠这两个字段定位赛季食谱，缺了它们一律回 U05「食谱未配置」。老菜谱传空串即可，参数与原先一致。
     */
    public static String useFarmFood(String cookbookId, String cuisineId, String cuisineType, String resultLevel) {
        StringBuilder sb = new StringBuilder();
        sb.append("[{\"cookbookId\":\"").append(cookbookId).append("\",\"cuisineId\":\"").append(cuisineId).append("\"");
        if (cuisineType != null && !cuisineType.isEmpty()) {
            sb.append(",\"cuisineType\":\"").append(cuisineType).append("\"");
        }
        sb.append(",\"requestType\":\"NORMAL\"");
        if (resultLevel != null && !resultLevel.isEmpty()) {
            sb.append(",\"resultLevel\":\"").append(resultLevel).append("\"");
        }
        sb.append(",\"sceneCode\":\"ANTFARM\",\"source\":\"chInfo_ch_appcenter__chsub_9patch\",\"useCuisine\":true,\"version\":\"").append(VERSION).append("\"}]");
        return call("com.alipay.antfarm.useFarmFood", sb.toString(), cookbookId + "|" + cuisineId);
    }

    /** 两参重载：GR 小鸡大厨调用入口，委托给 byff 的四参完整实现 */
    public static String useFarmFood(String cookbookId, String cuisineId) {
        return useFarmFood(cookbookId, cuisineId, null, null);
    }

    public static String collectKitchenGarbage() {
        return call("com.alipay.antfarm.collectKitchenGarbage", "[{\"requestType\":\"RPC\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"VILLA\"," + "\"version" + "\":\"unknown\"}]", "");
    }

    /* 日常任务 */

    public static String queryTabVideoUrl() {
        return call("com.alipay.antfarm.queryTabVideoUrl", "[{\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String videoDeliverModule(String bizId) {
        return call("alipay.content.reading.life.deliver.module", "[{\"bizId\":\"" + bizId + "\",\"bizType\":\"CONTENT\",\"chInfo\":\"ch_antFarm\"," + "\"refer" + "\":\"antFarm\",\"timestamp\":\"" + System.currentTimeMillis() + "\"}]", bizId);
    }

    public static String videoTrigger(String bizId) {
        return call("alipay.content.reading.life.prize.trigger", "[{\"bizId\":\"" + bizId + "\",\"bizType\":\"CONTENT\",\"prizeFlowNum\":\"VIDEO_TASK\",\"prizeType\":\"farmFeed\"}]", bizId);
    }

    /* 惊喜礼包 */
    public static String drawLotteryPlus() {
        return call("com.alipay.antfarm.drawLotteryPlus", "[{\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5 \",\"version\":\"\"}]", "");
    }

    /* 小麦 */

    public static String acceptGift() {
        return call("com.alipay.antfarm.acceptGift", "[{\"ignoreLimit\":false," + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String visitFriend(String friendFarmId) {
        return call("com.alipay.antfarm.visitFriend", "[{\"friendFarmId\":\"" + friendFarmId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", friendFarmId);
    }

    /* 小鸡日记 */
    public static String queryChickenDiaryList() {
        return call("com.alipay.antfarm.queryChickenDiaryList", "[{\"requestType\":\"NORMAL" + "\",\"sceneCode\":\"DIARY\",\"source\":\"antfarm_icon\"}]", "");
    }

    public static String queryChickenDiary(String queryDayStr) {
        return call("com.alipay.antfarm.queryChickenDiary", "[{\"queryDayStr\":\"" + queryDayStr + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"DIARY\"," + "\"source\":\"antfarm_icon\"}]", queryDayStr);
    }

    public static String diaryTietie(String diaryDate, String roleId) {
        return call("com.alipay.antfarm.diaryTietie", "[{\"diaryDate\":\"" + diaryDate + "\",\"requestType\":\"NORMAL\",\"roleId\":\"" + roleId + "\",\"sceneCode\":\"DIARY\"," + "\"source" + "\":\"antfarm_icon\"}]", diaryDate);
    }

    public static String visitAnimal() {
        return call("com.alipay.antfarm.visitAnimal", "[{\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String feedFriendAnimalVisit(String friendFarmId) {
        return call("com.alipay.antfarm.feedFriendAnimal", "[{\"friendFarmId\":\"" + friendFarmId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"visitChicken\",\"version\":\"" + VERSION + "\"}]", friendFarmId);
    }

    public static String visitAnimalSendPrize(String token) {
        return call("com.alipay.antfarm.visitAnimalSendPrize", "[{\"requestType\":\"NORMAL" + "\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"token\":\"" + token + "\",\"version\":\"" + VERSION + "\"}]", token);
    }

    public static String getMallHome(String bizType) {
        return getMallHome(bizType, 0);
    }

    /**
     * 乐园商店分页查询：服务端按下发 hasMore/nextStartIndex 分页，
     * 只查 startIndex=0 那一页会漏掉后面的道具，导致该兑换的没兑换。
     *
     * @param startIndex 起始位置，由上一页响应里的 nextStartIndex 推进
     */
    public static String getMallHome(String bizType, int startIndex) {
        return call("com.alipay.charitygamecenter.getMallHome", "[{\"bizType\":\"" + bizType + "\",\"pageSize\":10,\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"startIndex\":" + startIndex + "}]", bizType + "|" + String.valueOf(startIndex));
    }

    public static String getMallItemDetail(String spuId) {
        return call("com.alipay.charitygamecenter.getMallItemDetail", "[{\"bizType\":\"ANTFARM_GAME_CENTER\",\"itemId\":\"" + spuId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]", spuId);
    }

    public static String buyMallItem(String spuId, String skuId) {
        return call("com.alipay.charitygamecenter.buyMallItem", "[{\"bizType\":\"ANTFARM_GAME_CENTER\",\"ignoreHoldLimit\":false,\"itemId\":\"" + spuId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"subItemId\":\"" + skuId + "\"}]", spuId + "|" + skuId);
    }

    /*抽抽乐*/
    public static String listFarmDrawTask(String taskSceneCode) {
        return call("com.alipay.antfarm.listFarmTask", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"signSceneCode\":\"\",\"source\":\"H5\",\"taskSceneCode\":\"" + taskSceneCode + "\",\"topTask\":\"\"}]", taskSceneCode);
    }

    public static String receiveFarmDrawTimesTaskAward(String taskId, String awardType, String taskSceneCode) {
        return call("com.alipay.antfarm.receiveFarmTaskAward", "[{\"awardType\":\"" + awardType + "\",\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskId\":\"" + taskId + "\",\"taskSceneCode\":\"" + taskSceneCode + "\"}]", taskId);
    }

    public static String queryDrawMachineActivity(String otherScenes, String scene) {
        return call("com.alipay.antfarm.queryDrawMachineActivity", "[{\"otherScenes\":[\"" + otherScenes + "\"],\"requestType\":\"RPC\",\"scene\":\"" + scene + "\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]", scene + "|" + otherScenes);
    }

    public static String drawMachine(String scene) {
        return call("com.alipay.antfarm.drawMachine", "[{\"requestType\":\"RPC\",\"scene\":\"" + scene + "\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]", scene);
    }

    /* 抽抽乐
    public static String enterDrawMachine() {
        return call("com.alipay.antfarm.enterDrawMachine", "[{\"requestType\":\"RPC\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"icon\"}]", "");
    }
    
    public static String queryDrawMachineActivity() {
        return call("com.alipay.antfarm.queryDrawMachineActivity", "[{\"otherScenes\":[\"dailyDrawMachine\"],\"requestType\":\"RPC\",\"scene\":\"ipDrawMachine\",\"sceneCode\":\"ANTFARM\",\"source\":\"antfarm_villa\"}]", "");
    }
    
    public static String drawPrize() {
        return call("com.alipay.antfarm.DrawPrize", "[{\"requestType\":\"RPC\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]", "");
    }
    
    //
    public static String drawMachine() {
        return call("com.alipay.antfarm.drawMachine", "[{\"requestType\":\"RPC\",\"scene\":\"ipDrawMachine\",\"sceneCode\":\"ANTFARM\",\"source\":\"antfarm_villa\"}]", "");
    }
    
    public static String listFarmDrawTimesTask() {
        return call("com.alipay.antfarm.listFarmTask", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"signSceneCode\":\"\",\"source\":\"H5\",\"taskSceneCode\":\"ANTFARM_DRAW_TIMES_TASK\",\"topTask\":\"\"}]", "");
    }
    
    public static String listFarmDrawActivityTimeTask() {
        return call("com.alipay.antfarm.listFarmTask", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"signSceneCode\":\"\",\"source\":\"H5\",\"taskSceneCode\":\"ANTFARM_IP_DRAW_TASK\",\"topTask\":\"\"}]", "");
    }
    
    //{\"awardType\":\"DRAW_TIMES\",\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskId\":\"" + taskId + "\",\"taskSceneCode\":\"ANTFARM_DRAW_TIMES_TASK\"}
    //{"awardType":"IP_DRAW_MACHINE_DRAW_TIMES","requestType":"RPC","sceneCode":"ANTFARM","source":"antfarm_villa","taskId":"IP_SIGN_FREE","taskSceneCode":"ANTFARM_IP_DRAW_TASK"}
    public static String receiveFarmDrawTimesTaskAward(String taskId, String awardType, String taskSceneCode) {
        return call("com.alipay.antfarm.receiveFarmTaskAward", "[{\"awardType\":\"" + awardType + "\",\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskId\":\"" + taskId + "\",\"taskSceneCode\":\"" + taskSceneCode + "\"}]", taskId);
    }
    */
    public static String hireAnimal(String farmId, String animalId) {
        return call("com.alipay.antfarm.hireAnimal", "[{\"friendFarmId\":\"" + farmId + "\"," + "\"hireActionType\":\"HIRE_IN_FRIEND_FARM\",\"hireAnimalId\":\"" + animalId + "\",\"requestType" + "\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"sendCardChat\":false," + "\"source" + "\":\"H5\",\"version\":\"" + VERSION + "\"}]", animalId + "|" + farmId);
    }

    /** 雇佣自家农场的 NPC：与 {@link #hireAnimal(String, String)} 同一 RPC，改用 {@code HIRE_IN_SELF_FARM} 且 {@code isNpcAnimal=true} */
    public static String hireNpcAnimal(String animalId, String source) {
        String src = (source == null || source.isEmpty()) ? "H5" : source;
        String args1 = "[{\"hireActionType\":\"HIRE_IN_SELF_FARM\",\"hireAnimalId\":\"" + animalId + "\",\"isNpcAnimal\":true," + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"" + src + "\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.hireAnimal", args1, animalId);
    }

    public static String drawGameCenterAward() {
        return call("com.alipay.antfarm.drawGameCenterAward", "[{\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", "");
    }
    /*
    public static String queryGameList() {
        return call("com.alipay.antfarm.queryGameList", "[{\"commonDegradeResult" + "\":{\"deviceLevel\":\"high\",\"resultReason\":0,\"resultType\":0},\"platform\":\"Android\"," + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", "");
    }*/

    // 小鸡换装
    public static String listOrnaments() {
        return call("com.alipay.antfarm.listOrnaments", "[{\"pageNo\":\"1\"," + "\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"setsType\":\"ACHIEVEMENTSETS\"," + "\"source" + "\":\"H5\",\"subType\":\"sets\",\"type\":\"apparels\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String saveOrnaments(String animalId, String farmId, String ornaments) {
        return call("com.alipay.antfarm.saveOrnaments", "[{\"animalId\":\"" + StringUtil.escapeJson(animalId) + "\",\"farmId\":\"" + StringUtil.escapeJson(farmId) + "\",\"ornaments\":\"" + StringUtil.escapeJson(ornaments) + "\",\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", animalId);
    }

    // 亲密家庭
    public static String enterFamily() {
        String args = "[{\"fromAnn\":false,\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]";
        return call("com.alipay.antfarm.enterFamily", args, "");
    }

    /**
     * 同步家庭状态
     *
     * @param groupId     家庭ID
     * @param operType    要同步的信息类型
     *                    INTIMACY_VALUE : 亲密度
     *                    FAMILY_INTERACT_ACTION : 进行的活动
     *                    ANIMAL_STATUS : 小鸡状态
     *                    SLEEP_INFO|ANIMAL_STATUS : 小鸡状态与睡眠信息
     * @param syncUserIds 要同步的用户ID
     * @return String
     */
    public static String syncFamilyStatus(String groupId, String operType, String syncUserIds) {
        // INTIMACY_VALUE
        // FAMILY_INTERACT_ACTION
        // SLEEP_INFO|ANIMAL_STATUS
        // ANIMAL_STATUS|SLEEP_INFO
        // ANIMAL_STATUS
        String args = "[{\"groupId\":\"" + groupId + "\",\"operType\":\"" + operType + "\",\"requestType\":\"NORMAL" + "\"," + "\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"syncUserIds\":[\"" + syncUserIds + "\"]}]";
        return call("com.alipay.antfarm.syncFamilyStatus", args, groupId);
    }

    public static String familyReceiveFarmTaskAward(String taskId) {
        String args = "[{\"awardType\":\"FAMILY_INTIMACY\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\",\"taskId\":\"" + taskId + "\",\"taskSceneCode\":\"ANTFARM_FAMILY_TASK\"}]";
        return call("com.alipay.antfarm.receiveFarmTaskAward", args, taskId);
    }

    public static String familyAwardList() {
        String args = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]";
        return call("com.alipay.antfarm.familyAwardList", args, "");
    }

    public static String receiveFamilyAward(String rightId) {
        String args = "[{\"requestType\":\"NORMAL\",\"rightId\":\"" + rightId + "\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\"}]";
        return call("com.alipay.antfarm.receiveFamilyAward", args, rightId);
    }

    public static String familySleep(String groupId) {
        String args = "[{\"groupId\":\"" + groupId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\",\"spaceType\":\"ChickFamily\"}]";
        return call("com.alipay.antfarm.sleep", args, groupId);
    }

    public static String familyWakeUp() {
        String args = "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"aixinxiaowutojiating\"}]";
        return call("com.alipay.antfarm.wakeUp", args, "");
    }

    public static String familyEatTogether(String groupId, JSONArray cuisines, JSONArray EatTogetherUserIds) {
        String args = "[{\"cuisines\":" + cuisines + ",\"friendUserIds\":" + EatTogetherUserIds + ",\"groupId\":\"" + groupId + "\",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"spaceType\":\"ChickFamily\"}]";
        return call("com.alipay.antfarm.familyEatTogether", args, groupId);
    }

    public static String familyTaskTips(JSONArray familyAnimalsExceptUser) {
        String args = "[{\"animals\":" + familyAnimalsExceptUser.toString() + ",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"taskSceneCode\":\"ANTFARM_FAMILY_TASK\",\"timeZoneId\":\"Asia/Shanghai\"}]";
        return call("com.alipay.antfarm.familyTaskTips", args, "");
    }

    /*
    public static String OpenAIPrivatePolicy() {
        String args = "[{\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]";
        return call("com.alipay.antfarm.OpenAIPrivatePolicy", args, "");
    }*/
    public static String OpenAIPrivatePolicy() throws JSONException {
        JSONObject args = new JSONObject();
        args.put("privatePolicyIdList", new JSONArray().put("AI_CHICK_PRIVATE_POLICY"));
        args.put("requestType", "NORMAL");
        args.put("sceneCode", "ANTFARM");
        args.put("source", "H5");
        args.put("version", VERSION);
        String params = "[" + args + "]";
        return call("com.alipay.antfarm.OpenPrivatePolicy", params, "");
    }

    public static String deliverSubjectRecommend(JSONArray userIds) throws JSONException {
        JSONObject args = new JSONObject();
        args.put("friendUserIds", userIds);
        args.put("requestType", "NORMAL");
        args.put("sceneCode", "ChickFamily");
        args.put("source", "H5");
        String params = "[" + args + "]";
        return call("com.alipay.antfarm.deliverSubjectRecommend", params, "");
    }

    public static String deliverContentExpand(String ariverRpcTraceId, String eventId, String eventName, String memo, String resultCode, String sceneId, String sceneName, boolean success, JSONArray userIds) throws JSONException {
        JSONObject args = new JSONObject();
        args.put("ariverRpcTraceId", ariverRpcTraceId);
        args.put("eventId", eventId);
        args.put("eventName", eventName);
        args.put("friendUserIds", userIds);
        args.put("memo", memo);
        args.put("requestType", "NORMAL");
        args.put("resultCode", resultCode);
        args.put("sceneCode", "ANTFARM");
        args.put("sceneId", sceneId);
        args.put("sceneName", sceneName);
        args.put("source", "H5");
        args.put("success", success);
        String params = "[" + args + "]";
        return call("com.alipay.antfarm.DeliverContentExpand", params, "");
    }

    public static String QueryExpandContent(String deliverId) throws JSONException {
        JSONObject args = new JSONObject();
        args.put("deliverId", deliverId);
        args.put("requestType", "NORMAL");
        args.put("sceneCode", "ANTFARM");
        args.put("source", "H5");
        String params = "[" + args + "]";
        return call("com.alipay.antfarm.QueryExpandContent", params, deliverId);
    }

    public static String deliverMsgSend(String groupId, JSONArray userIds, String content, String deliverId) throws JSONException {
        JSONObject args = new JSONObject();
        args.put("content", content);
        args.put("deliverId", deliverId);
        args.put("friendUserIds", userIds);
        args.put("groupId", groupId);
        args.put("mode", "AI");
        args.put("requestType", "NORMAL");
        args.put("sceneCode", "ANTFARM");
        args.put("source", "H5");
        args.put("spaceType", "ChickFamily");
        String params = "[" + args + "]";
        return call("com.alipay.antfarm.DeliverMsgSend", params, groupId);
    }

    /*
    public static String inviteFriendVisitFamily(JSONArray inviteList) {
        String args = "[{\"inviteList\":" + inviteList.toString() + ",\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]";
        return call("com.alipay.antfarm.inviteFriendVisitFamily", args, "");
    }
    */
    public static String batchInviteP2P(String ownerGroupId, String inviteUID) {
        String args = "[{\"inviteP2PVOList\":[{\"beInvitedUserId\":\"" + inviteUID + "\",\"bizTraceId\":\"\"}],\"invitedBizExtendInfo\":{\"familyId\":\"" + ownerGroupId + "\",\"inviteSceneCode\":\"ANTFARM_FAMILY_INVITE\"},\"linkParams\":{\"groupId\":\"" + ownerGroupId + "\",\"inviteSceneCode" + "\":\"ANTFARM_FAMILY_INVITE\",\"inviteUserId\":\"" + UserIdMap.getCurrentUid() + "\",\"source\":\"familyInvite\"},\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM_FAMILY_INVITE\",\"source\":\"antfarm\"}]";
        return call("com.alipay.antiep.batchInviteP2P", args, inviteUID + "|" + ownerGroupId);
    }

    public static String assignFamilyMember(String assignAction, String beAssignUser) {
        String args = "[{\"assignAction\":\"" + assignAction + "\",\"beAssignUser\":\"" + beAssignUser + "\",\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\"}]";
        return call("com.alipay.antfarm.assignFamilyMember", args, beAssignUser + "|" + assignAction);
    }

    public static String clickForGiftV2(String foodType, int giftIndex) {
        String args = "[{\"foodType\":\"" + foodType + "\",\"giftIndex\":" + giftIndex + ",\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]";
        return call("com.alipay.antfarm.clickForGiftV2", args, foodType + "|" + String.valueOf(giftIndex));
    }

    /**
     * 查询物品列表（ip抽抽乐）
     *
     * @param activityId 活动ID（如图片中的 ipDrawMachine_260112）
     * @param pageSize   每页数量 * @param startIndex 起始索引
     * @return 返回结果JSON字符串
     */
    public static String getItemList(String activityId, int pageSize, int startIndex) {
        String data = "[{" + "\"activityId\":\"" + activityId + "\"," + "\"pageSize\":" + pageSize + "," + "\"requestType\":\"RPC\"," + "\"sceneCode\":\"ANTFARM_IP_DRAW_MALL\"," + "\"source\":\"antfarm.villa\"," + "\"startIndex\":" + startIndex + "}]";
        return call("com.alipay.antiep.itemList", data, activityId);
    }

    private static String generateRequestId() {
        long timestamp = System.currentTimeMillis();
        // 生成16位随机长整型数字（正数）
        long randomNum = (long) ((Math.random() * 9 + 1) * Math.pow(10, 15));
        return timestamp + "_" + randomNum;
    }

    /**
     * ip抽抽乐兑换装扮
     *
     * @param spuId      标准产品单元ID
     * @param skuId      库存保持单位ID
     * @param activityId 活动ID (例如: ipDrawMachine_260112)
     * @param sceneCode  场景代码 (例如: ANTFARM_IP_DRAW_MALL)
     * @param source     来源
     * @return 返回结果JSON字符串
     */
    public static String exchangeBenefit(String spuId, String skuId, String activityId, String sceneCode, String source) {
        String requestId = generateRequestId();
        try {
            JSONObject requestDataItem = new JSONObject();

            JSONObject context = new JSONObject();
            context.put("activityId", activityId);

            requestDataItem.put("context", context);
            requestDataItem.put("requestId", requestId);
            requestDataItem.put("requestType", "RPC");
            requestDataItem.put("sceneCode", sceneCode);
            requestDataItem.put("skuId", skuId);
            requestDataItem.put("source", source);
            requestDataItem.put("spuId", spuId);
            JSONArray requestData = new JSONArray().put(requestDataItem);

            return call("com.alipay.antcommonweal.exchange.h5.exchangeBenefit", requestData.toString(), "");
        } catch (JSONException e) {
            Log.printStackTrace("exchangeBenefit Error", e);
            return "";
        }
    }

    /**
     * 领取蚂蚁庄园游戏中心奖励 (开宝箱)
     *
     * @param drawTimes 开启次数
     */
    public static String drawGameCenterAward(int drawTimes) {
        return call("com.alipay.antfarm.drawGameCenterAward", "[{" + "  \"drawTimes\": " + drawTimes + "," + "  \"requestType\": \"NORMAL\"," + "  \"sceneCode\": \"ANTFARM\"," + "  \"source\": \"H5\"," + "  \"version\": \"" + VERSION + "\"" + "}]", String.valueOf(drawTimes));
    }

    /**
     * 查询排位赛入口信息
     * 返回 hasUnReceivedAward 表示是否有待领取的奖励
     */
    public static String queryCompetitionEntranceInfo() {
        return call("com.alipay.antfarm.queryCompetitionEntranceInfo", "[{" + "  \"requestType\": \"NORMAL\"," + "  \"sceneCode\": \"ANTFARM\"," + "  \"source\": \"H5\"," + "  \"version\": \"" + VERSION + "\"" + "}]", "");
    }

    /**
     * 进入排位赛排名页面（加入排位赛）
     */
    public static String enterDonationCompetitionRank() {
        return call("com.alipay.antfarm.enterDonationCompetitionRank", "[{" + "  \"requestType\": \"NORMAL\"," + "  \"sceneCode\": \"ANTFARM\"," + "  \"source\": \"H5\"," + "  \"version\": \"" + VERSION + "\"" + "}]", "");
    }

    /**
     * 设置排位赛配置（退出排位赛使用 action="EXIT"）
     */
    public static String setDonationCompetitionConf(String action) {
        return call("com.alipay.antfarm.setDonationCompetitionConf", "[{" + "  \"action\": \"" + action + "\"," + "  \"requestType\": \"NORMAL\"," + "  \"sceneCode\": \"ANTFARM\"," + "  \"source\": \"H5\"," + "  \"version\": \"" + VERSION + "\"" + "}]", action);
    }

    /**
     * 查询排位赛奖励列表页面
     */
    public static String enterCompetitionAwardPage() {
        return call("com.alipay.antfarm.enterCompetitionAwardPage", "[{" + "  \"requestType\": \"NORMAL\"," + "  \"sceneCode\": \"ANTFARM\"," + "  \"source\": \"H5\"," + "  \"version\": \"" + VERSION + "\"" + "}]", "");
    }

    /**
     * 查询爱心鸡结号(S2)竞赛任务列表，响应含 taskList。
     */
    public static String listCompetitionTask() {
        return call("com.alipay.antfarm.listCompetitionTask", "[{" + "  \"requestType\": \"NORMAL\"," + "  \"sceneCode\": \"ANTFARM\"," + "  \"source\": \"H5\"," + "  \"version\": \"" + VERSION + "\"" + "}]", "");
    }

    /**
     * 领取爱心鸡结号(S2)竞赛任务奖励（如轮次-500颗蛋任务）。
     * 注意：接口在 com.alipay.antieptask 包下，taskType 取任务项的 taskType 字段。
     */
    public static String receiveCompetitionTaskAward(String taskType, int awardCount) {
        String args1 = "[{\"awardCountForReceive\":" + awardCount + ",\"ignoreLimit\":true,\"requestType\":\"RPC\",\"sceneCode\":\"ANTFARM_PK_COMPETITION\",\"source\":\"antfarm\",\"taskType\":\"" + taskType + "\"}]";
        return call("com.alipay.antieptask.receiveTaskAwardantfarm", args1, taskType);
    }

    /**
     * 领取排位赛奖励
     */
    //{"requestType":"NORMAL","rightsId":"0501_16","sceneCode":"ANTFARM","source":"H5","version":"1.8.2302070202.46"}
    public static String receiveDonationLevelReward(String rightsId) {
        return call("com.alipay.antfarm.receiveDonationLevelReward", "[{" + "  \"requestType\": \"NORMAL\"," + "  \"rightsId\": \"" + rightsId + "\"," + "  \"sceneCode\": \"ANTFARM\"," + "  \"source\": \"H5\"," + "  \"version\": \"" + VERSION + "\"" + "}]", rightsId);
    }

    public static String receiveDonationCompetitionProgressAward() {
        return call("com.alipay.antfarm.receiveDonationCompetitionProgressAward", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"" + "}]", "");
    }

    /**
     * 爱心鸡结号(S2赛季)领取动作。
     * 注：抓包中仅出现此唯一 S2 动作接口，真实「领取奖励」是否走它仍需点击领取的抓包确认。
     */
    public static String deliverChickTeam() {
        return call("com.alipay.antfarm.DeliverChickTeam", "[{\"requestType\":\"NORMAL\",\"sceneCode\":\"ANTFARM\",\"source\":\"H5\",\"version\":\"" + VERSION + "\"}]", "");
    }


    /**
     * 查询游戏列表 (如：蚂蚁农场、庄园等)
     * 对应 methodName: com.alipay.charitygamecenter.queryGameList
     */
    public static String queryGameList() {
        // 按照你提供的 JSON 结构进行字符串拼接
        // 注意：requestData 是一个数组，内部包含一个对象
        String data = "[{" + "\"bizType\":\"ANTFARM\"," + "\"commonDegradeFilterRequest\":{" + "\"deviceLevel\":\"high\"," + "\"platform\":\"Android\"," + "\"unityDeviceLevel\":\"high\"" + "}," + "\"recentAppRecordList\":[]," + "\"requestType\":\"NORMAL\"," + "\"sceneCode\":\"ANTFARM\"," + "\"source\":\"H5\"," + "\"version\":\"" + VERSION + "\"" + "}]";

        return call("com.alipay.charitygamecenter.queryGameList", data, "");
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String cookAiKitchen(String a, String b) {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====
    public static String enterAiKitchen() {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String finishTaskantfarm(String a, String b, String c, String d) {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String getAiKitchenCookbookInfo(String a) {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String listAiKitchenTask() {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String queryAiKitchenDishDetail(String a, String b) {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====

    public static String shareAiKitchenIngredient(String a, String b, String c) {
        return "";
    }

    // ===== Sesame-F 融合补回（GR 能力，byff 未包含） =====
    public static final String AI_KITCHEN_TASK_SCENE = "AI_KITCHEN";

    // ==================== 统一请求治理入口 ====================

    /** 统一请求入口：先门控（熔断→同 key 上限→分类每日预算）再发请求，结果分级登记并按节拍等待。 */
    static String call(String api, String args, String detail) {
        return call(api, args, detail, 3, -1);
    }

    /** 单次尝试入口（不重试）：家庭任务循环自己控制重试与间隔，避免 RPC 桥超时长时间阻塞。 */
    static String callOnce(String api, String args, String detail) {
        return call(api, args, detail, 1, 0);
    }

    private static String call(String api, String args, String detail, int tryCount, int retryInterval) {
        String category = categoryOf(api, args);
        if (!FarmRequestGate.allow(requestKey(api, detail), category)) {
            return "{}";
        }
        String resp;
        try {
            resp = ApplicationHook.requestString(api, args, tryCount, retryInterval);
        } catch (Throwable t) {
            FarmRequestGate.recordFailure();
            Log.record("蚂蚁庄园 RPC异常：" + api + "[" + t.getClass().getSimpleName() + "]");
            FarmRequestGate.sleep();
            return "{}";
        }
        FarmRequestGate.record(resp);
        FarmRequestGate.sleep();
        return resp;
    }

    /**
     * 按接口路径（配合参数里的场景码）归类到 {@code MemberActionBudget.CAT_FARM_*}。
     *
     * <p>庄园有 100+ 接口且多个方法共用同一路径（{@code listFarmTask} /
     * {@code receiveFarmTaskAward} / {@code sleep} / {@code wakeUp}）：默认按路径归主业务类，
     * 再用参数里的场景码把「小鸡大厨任务」「抽抽乐任务」「家庭任务」分出去。
     */
    static String categoryOf(String api, String args) {
        String name = api == null ? "" : api;
        String arg = args == null ? "" : args;
        String upper = arg.toUpperCase(java.util.Locale.ROOT);
        if (name.endsWith(".antfarm.listFarmTask") || name.endsWith(".antfarm.doFarmTask")
                || name.endsWith(".antiep.finishTask") || name.endsWith(".antfarm.receiveFarmTaskAward")
                || name.endsWith(".antieptask.receiveTaskAwardantfarm")
                || name.endsWith(".antieptask.finishTaskantfarm")
                || name.endsWith(".antfarm.getAnswerInfo") || name.endsWith(".antfarm.sign")) {
            if (name.endsWith(".antieptask.finishTaskantfarm") || upper.contains("AI_KITCHEN")) {
                return MemberActionBudget.CAT_FARM_KITCHEN;
            }
            if (upper.contains("DRAW_MACHINE") || upper.contains("IP_DRAW") || upper.contains("DRAW_TASK")) {
                return MemberActionBudget.CAT_FARM_GAME;
            }
            if (upper.contains("FAMILY_TASK")) {
                return MemberActionBudget.CAT_FARM_CHICKEN;
            }
            return MemberActionBudget.CAT_FARM_TASK;
        }
        if (name.contains("antfarm.enterFarm") || name.endsWith(".antfarm.syncAnimalStatus")
                || name.endsWith(".antfarm.queryLoveCabin") || name.endsWith(".antfarm.listFarmTool")
                || name.endsWith(".antfarm.listActivityInfo") || name.endsWith(".antfarm.listOrnaments")
                || name.endsWith(".antfarm.saveOrnaments") || name.endsWith(".OpenPrivatePolicy")
                || name.endsWith(".OpenAIPrivatePolicy") || name.endsWith(".antfarm.queryTabVideoUrl")) {
            return MemberActionBudget.CAT_FARM_HOME;
        }
        if (name.endsWith(".antfarm.feedAnimal") || name.endsWith(".antfarm.useFarmTool")
                || name.endsWith(".antfarm.useFarmFood") || name.endsWith(".antfarm.sleep")
                || name.endsWith(".antfarm.wakeUp") || name.endsWith(".antfarm.recallAnimal")
                || name.endsWith(".antorchard.recallAnimal") || name.endsWith(".antfarm.sendBackAnimal")
                || name.endsWith(".antfarm.hireAnimal") || name.endsWith(".antfarm.listToolTaskDetails")
                || name.endsWith(".antfarm.receiveToolTaskReward")) {
            return MemberActionBudget.CAT_FARM_FEED;
        }
        if (name.endsWith(".antfarm.harvestProduce") || name.endsWith(".antfarm.collectManurePot")
                || name.endsWith(".antfarm.acceptGift") || name.endsWith(".antfarm.clickForGiftV2")) {
            return MemberActionBudget.CAT_FARM_HARVEST;
        }
        if (name.endsWith(".antfarm.feedFriendAnimal") || name.endsWith(".antfarm.visitFriend")
                || name.endsWith(".antfarm.visitAnimal") || name.endsWith(".antfarm.visitAnimalSendPrize")
                || name.endsWith(".antfarm.notifyFriend") || name.endsWith(".antfarm.rewardFriend")
                // 好友榜是纯好友数据分页（通知赶鸡、雇佣小鸡都靠它按页扫），不该占捐蛋额度：
                // 归进捐蛋时 140 次/天十几轮就被页数吃光，扫描被拒后静默跳过，表现为「通知赶鸡不提醒」
                || name.endsWith(".antfarm.rankingList")
                || (name.startsWith("com.alipay.antiep.") && !name.endsWith(".antiep.itemList"))) {
            return MemberActionBudget.CAT_FARM_FRIEND;
        }
        if (name.endsWith(".antfarm.enterKitchen") || name.endsWith(".antfarm.cook")
                || name.endsWith(".antfarm.makeSnack") || name.endsWith(".antfarm.collectDailyFoodMaterial")
                || name.endsWith(".antfarm.collectDailyLimitedFoodMaterial")
                || name.endsWith(".antfarm.queryFoodMaterialPack")
                || name.endsWith(".antorchard.farmFoodMaterialCollect")
                || name.endsWith(".antfarm.collectKitchenGarbage") || name.endsWith(".cookAiKitchen")
                || name.endsWith(".enterAiKitchen") || name.endsWith(".getAiKitchenCookbookInfo")
                || name.endsWith(".queryAiKitchenDishDetail") || name.endsWith(".shareAiKitchenIngredient")) {
            return MemberActionBudget.CAT_FARM_KITCHEN;
        }
        if (name.endsWith(".antfarm.enterFamily") || name.endsWith(".antfarm.syncFamilyStatus")
                || name.endsWith(".antfarm.familyAwardList") || name.endsWith(".antfarm.receiveFamilyAward")
                || name.endsWith(".antfarm.familyEatTogether") || name.endsWith(".antfarm.familyTaskTips")
                || name.endsWith(".antfarm.DeliverChickTeam") || name.endsWith(".antfarm.DeliverMsgSend")
                || name.endsWith(".antfarm.DeliverContentExpand")
                || name.endsWith(".antfarm.deliverSubjectRecommend")
                || name.endsWith(".antfarm.QueryExpandContent")
                || name.endsWith(".antfarm.queryChickenDiary")
                || name.endsWith(".antfarm.queryChickenDiaryList")
                || name.endsWith(".antfarm.diaryTietie") || name.endsWith(".antfarm.inviteFriendVisitFamily")
                || name.endsWith(".antfarm.assignFamilyMember")) {
            return MemberActionBudget.CAT_FARM_CHICKEN;
        }
        if (name.endsWith(".antfarm.getCharityAccount") || name.endsWith(".antfarm.getProjectInfo")
                || name.endsWith(".antfarm.donation") || name.endsWith(".antfarm.getSoldByProjectInfo")
                || name.endsWith(".antfarm.queryCompetitionEntranceInfo")
                || name.endsWith(".antfarm.enterDonationCompetitionRank")
                || name.endsWith(".antfarm.setDonationCompetitionConf")
                || name.endsWith(".antfarm.enterCompetitionAwardPage")
                || name.endsWith(".antfarm.listCompetitionTask")
                || name.endsWith(".antfarm.receiveDonationLevelReward")
                || name.endsWith(".antfarm.receiveDonationCompetitionProgressAward")) {
            return MemberActionBudget.CAT_FARM_DONATE;
        }
        if (name.endsWith(".antfarm.initFarmGame") || name.endsWith(".antfarm.recordFarmGame")
                || name.endsWith(".antfarm.drawLotteryPlus") || name.endsWith(".antfarm.drawMachine")
                || name.endsWith(".antfarm.enterDrawMachine") || name.endsWith(".antfarm.DrawPrize")
                || name.endsWith(".antfarm.queryDrawMachineActivity")
                || name.endsWith(".antfarm.drawGameCenterAward")
                || name.endsWith(".antfarm.queryGameList") || name.endsWith(".antfarm.queryOptionalPlay")
                || name.startsWith("com.alipay.charitygamecenter.")
                || name.startsWith("alipay.content.reading.life.")
                // 读书小游戏走的是另一套前缀，漏配会落到兜底 OTHER（60 次/天），和好友榜同一类问题
                || name.startsWith("com.alipay.reading.game.")
                || name.endsWith(".antcommonweal.exchange.h5.exchangeBenefit")
                || name.endsWith(".antiep.itemList")) {
            return MemberActionBudget.CAT_FARM_GAME;
        }
        return MemberActionBudget.CAT_FARM_OTHER;
    }

    /** requestKey = 接口名 + 关键参数，用于同 key 单轮尝试上限。 */
    static String requestKey(String api, String detail) {
        String name = api == null ? "" : api;
        String d = detail == null ? "" : detail.trim();
        return d.isEmpty() ? name : name + "|" + d;
    }
}