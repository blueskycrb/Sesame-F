package io.github.daqinshihuang.sesame.model.task.antOcean;

import org.json.JSONArray;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.RandomUtil;
import io.github.daqinshihuang.sesame.util.StringUtil;


/**
 * @author Constanline
 * @since 2023/08/01
 */
public class AntOceanRpcCall {
    //private static final String VERSION = "20230901";
    public static final String VERSION = "20241203";

    /**
     * 统一请求入口：先过海洋闸门（熔断 / 同 key 尝试上限 / 分类每日预算），
     * 再发请求并登记结果（驱动熔断），最后按统一节拍等待。
     * 闸门拒绝时返回 null，调用方经 {@code parse()} 判空后跳过本轮该项动作。
     */
    private static String call(String api, String args, String detail) {
        String category = categoryOf(api, args);
        if (!OceanRequestGate.allow(requestKey(api, detail), category)) {
            return null;
        }
        String raw;
        try {
            raw = ApplicationHook.requestString(api, args);
        } catch (Throwable t) {
            OceanRequestGate.recordFailure();
            OceanRequestGate.sleep();
            return null;
        }
        OceanRequestGate.record(raw);
        OceanRequestGate.sleep();
        return raw;
    }

    /** RPC 方法（+ 场景参数）→ 海洋预算分类。 */
    static String categoryOf(String api, String args) {
        if (api == null) {
            return MemberActionBudget.CAT_OCEAN_OTHER;
        }
        if (api.startsWith("alipay.antaifish.h5.")) {
            return MemberActionBudget.CAT_OCEAN_ANTFISH;
        }
        if (api.equals("com.alipay.antieptask.listTaskopengreen")
                || api.equals("com.alipay.antieptask.receiveTaskAwardopengreen")) {
            return MemberActionBudget.CAT_OCEAN_ANTFISH_TASK;
        }
        if (api.equals("com.alipay.antiep.finishTask")
                || api.equals("com.alipay.antiep.receiveTaskAward")) {
            if (args != null && args.contains("ANTAIFISH")) {
                return MemberActionBudget.CAT_OCEAN_ANTFISH_TASK;
            }
            if (args != null && args.contains("ANTOCEAN_AVATAR_TASK")) {
                return MemberActionBudget.CAT_OCEAN_REPLICA;
            }
            return MemberActionBudget.CAT_OCEAN_TASK;
        }
        if (api.equals("alipay.antocean.ocean.h5.queryReplicaHome")
                || api.equals("alipay.antocean.ocean.h5.collectReplicaAsset")
                || api.equals("alipay.antocean.ocean.h5.unLockReplicaPhase")
                || api.equals("alipay.antocean.ocean.h5.queryReplicaTaskList")) {
            return MemberActionBudget.CAT_OCEAN_REPLICA;
        }
        if (api.equals("alipay.antocean.ocean.h5.queryUserRanking")
                || api.equals("alipay.antocean.ocean.h5.fillUserFlag")
                || api.equals("alipay.antocean.ocean.h5.queryFriendPage")
                || api.equals("alipay.antocean.ocean.h5.cleanFriendOcean")
                || api.equals("alipay.antocean.ocean.h5.cleanOcean")) {
            return MemberActionBudget.CAT_OCEAN_FRIEND;
        }
        if (api.equals("alipay.antocean.ocean.h5.queryTaskList")) {
            if (args != null && args.contains("ANTOCEAN_AVATAR_TASK")) {
                return MemberActionBudget.CAT_OCEAN_REPLICA;
            }
            return MemberActionBudget.CAT_OCEAN_TASK;
        }
        if (api.equals("alipay.antocean.ocean.h5.exchangeProp")
                || api.equals("alipay.antocean.ocean.h5.usePropByType")
                || api.equals("alipay.antocean.ocean.h5.queryFishList")) {
            return MemberActionBudget.CAT_OCEAN_PROP;
        }
        if (api.equals("com.alipay.reading.game.dada.openDailyAnswer.getQuestion")
                || api.equals("com.alipay.reading.game.dada.openDailyAnswer.submitAnswer")
                || api.equals("com.alipay.reading.game.dada.mdap.record")) {
            return MemberActionBudget.CAT_OCEAN_ANSWER;
        }
        if (api.startsWith("alipay.antocean.ocean.h5.")
                || api.equals("alipay.antmember.forest.h5.collectEnergy")) {
            return MemberActionBudget.CAT_OCEAN_HOME;
        }
        return MemberActionBudget.CAT_OCEAN_OTHER;
    }

    /** 请求键：方法 + 关键参数摘要，用于同 key 单轮尝试上限（循环/探针按分类放宽）。 */
    static String requestKey(String api, String detail) {
        String a = api == null ? "" : api;
        String d = detail == null ? "" : detail;
        return d.isEmpty() ? a : a + "|" + d;
    }

    public static String getUniqueId() {
        return String.valueOf(System.currentTimeMillis()) + RandomUtil.nextLong();
    }

    /**
     * 海洋摸鱼专用 uniqueId 生成
     * 格式：8位随机字母数字 + "mql" + 4位随机字母数字
     * 例如：ih4tq6q5mql40hnc
     */
    public static String getAntfishUniqueId() {
        // 生成随机字母数字字符串
        String chars = "abcdefghijklmnopqrstuvwxyz0123456789";
        StringBuilder sb = new StringBuilder();

        // 前8位随机
        for (int i = 0; i < 8; i++) {
            int index = (int) (Math.random() * chars.length());
            sb.append(chars.charAt(index));
        }

        // 中间固定 "mql"
        sb.append("mql");

        // 后4位随机
        for (int i = 0; i < 4; i++) {
            int index = (int) (Math.random() * chars.length());
            sb.append(chars.charAt(index));
        }

        return sb.toString();
    }

    public static String queryOceanStatus() {
        return call("alipay.antocean.ocean.h5.queryOceanStatus",
                "[{\"source" + "\":\"chInfo_ch_appcenter__chsub_9patch\"}]", "");
    }

    public static String queryHomePage() {
        return call("alipay.antocean.ocean.h5.queryHomePage",
                "[{\"source\":\"ANT_FOREST\"," + "\"uniqueId\":\"" + getUniqueId() + "\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String cleanOcean(String userId) {
        return call("alipay.antocean.ocean.h5.cleanOcean",
                "[{\"cleanedUserId\":\"" + userId + "\",\"source\":\"ANT_FOREST\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                userId == null ? "" : userId);
    }

    public static String ipOpenSurprise() {
        return call("alipay.antocean.ocean.h5.ipOpenSurprise",
                "[{\"source" + "\":\"chInfo_ch_appcenter__chsub_9patch\",\"uniqueId\":\"" + getUniqueId() + "\"}]", "");
    }

    public static String collectReplicaAsset() {
        return call("alipay.antocean.ocean.h5.collectReplicaAsset",
                "[{\"replicaCode" + "\":\"avatar\",\"source\":\"senlinzuoshangjiao\",\"uniqueId\":\"" + getUniqueId() + "\",\"version" + "\":\"" + VERSION + "\"}]", "");
    }

    public static String receiveTaskAward(String sceneCode, String taskType) {
        return call("com.alipay.antiep.receiveTaskAward",
                "[{\"ignoreLimit\":false," + "\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"ANT_FOREST\"," + "\"taskType\":\"" + taskType + "\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                (sceneCode == null ? "" : sceneCode) + "/" + (taskType == null ? "" : taskType));
    }

    //{"outBizNo":"DAOLIU_DGLS_DJW_GAME_0.3019771350367262","requestType":"RPC","sceneCode":"ANTOCEAN_TASK","source":"ANTFOCEAN","taskType":"DAOLIU_DGLS_DJW_GAME","uniqueId":"17650320609214893495659423217"}
    public static String finishTask(String sceneCode, String taskType) {
        String outBizNo = taskType + "_" + RandomUtil.nextDouble();
        return call("com.alipay.antiep.finishTask",
                "[{\"outBizNo\":\"" + outBizNo + "\"," + "\"requestType\":\"RPC\",\"sceneCode\":\"" + sceneCode + "\",\"source\":\"ANTFOCEAN\"," + "\"taskType\":\"" + taskType + "\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                (sceneCode == null ? "" : sceneCode) + "/" + (taskType == null ? "" : taskType));
    }

    public static String queryTaskList() {
        return call("alipay.antocean.ocean.h5.queryTaskList",
                "[{\"extend\":{}," + "\"fromAct\":\"dynamic_task\",\"sceneCode\":\"ANTOCEAN_TASK\",\"source\":\"ANT_FOREST\"," + "\"uniqueId\":\"" + getUniqueId() + "\",\"version\":\"" + VERSION + "\"}]", "");
    }

    public static String unLockReplicaPhase(String replicaCode, String replicaPhaseCode) {
        return call("alipay.antocean.ocean.h5.unLockReplicaPhase",
                "[{\"replicaCode\":\"" + replicaCode + "\",\"replicaPhaseCode\":\"" + replicaPhaseCode + "\",\"source" + "\":\"senlinzuoshangjiao\",\"uniqueId\":\"" + getUniqueId() + "\",\"version\":\"20220707" + "\"}]",
                (replicaCode == null ? "" : replicaCode) + "/" + (replicaPhaseCode == null ? "" : replicaPhaseCode));
    }

    public static String queryReplicaHome() {
        // source : senlinzuoshangjiao seaAreaList
        String args = "[{\"replicaCode\":\"avatar\",\"source\":\"seaAreaList\",\"uniqueId\":\"" + getUniqueId() + "\"}]";
        return call("alipay.antocean.ocean.h5.queryReplicaHome", args, "");
    }

    public static String queryReplicaTaskList() {
        return call("alipay.antocean.ocean.h5.queryTaskList",
                "[{\"fromAct\":\"dynamic_task" + "\",\"sceneCode\":\"ANTOCEAN_AVATAR_TASK\"," + "\"source\":\"seaAreaList\",\"uniqueId\":\"" + getUniqueId() + "\",\"version\":\"" + VERSION + "\"}]",
                "AVATAR_TASK");
    }

    public static String receiveReplicaTaskAward(String taskType) {
        return call("com.alipay.antiep.receiveTaskAward",
                "[{\"ignoreLimit\":\"false\"," + "\"requestType\":\"RPC\",\"sceneCode\":\"ANTOCEAN_AVATAR_TASK\",\"source\":\"ANTFOCEAN\"," + "\"taskType\":\"" + taskType + "\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                taskType == null ? "" : taskType);
    }

    public static String repairSeaArea() {
        return call("alipay.antocean.ocean.h5.repairSeaArea",
                "[{\"source" + "\":\"chInfo_ch_appcenter__chsub_9patch\",\"uniqueId\":\"" + getUniqueId() + "\"}]", "");
    }

    public static String queryOceanPropList() {
        String args = "[{\"skipPropId\":false,\"source\":\"ANT_FOREST\",\"uniqueId\":\"" + getUniqueId() + "\"}]";
        return call("alipay.antocean.ocean.h5.queryOceanPropList", args, "");
    }

    public static String queryOceanPropList(String propTypeList) {
        String args = "[{\"propTypeList\":\"" + propTypeList + "\",\"skipPropId\":false,\"source\":\"ANT_FOREST\"," + "\"uniqueId\":\"" + getUniqueId() + "\"}]";
        return call("alipay.antocean.ocean.h5.queryOceanPropList", args,
                propTypeList == null ? "" : propTypeList);
    }

    //{"source":"chInfo_ch_appcollect__chsub_my-recentlyUsed","uniqueId":"17633854642859766978436206832"}
    public static String createSeaAreaExtraCollect() {
        return call("alipay.antocean.ocean.h5.createSeaAreaExtraCollect",
                "[{\"source\":\"chInfo_ch_appcollect__chsub_my-recentlyUsed\",\"uniqueId\":\"" + getUniqueId() + "\"}]", "");
    }

    public static String querySeaAreaDetailList() {
        return call("alipay.antocean.ocean.h5.querySeaAreaDetailList",
                "[{\"seaAreaCode" + "\":\"\",\"source\":\"chInfo_ch_appcenter__chsub_9patch\",\"targetUserId\":\"\",\"uniqueId\":\"" + getUniqueId() + "\"}]", "");
    }

    public static String queryOceanChapterList() {
        return call("alipay.antocean.ocean.h5.queryOceanChapterList",
                "[{\"source" + "\":\"chInfo_ch_url-https://2021003115672468.h5app.alipay.com/www/atlasOcean.html\",\"uniqueId\":\"" + getUniqueId() + "\"}]", "");
    }

    public static String switchOceanChapter(String chapterCode) {
        return call("alipay.antocean.ocean.h5.switchOceanChapter",
                "[{\"chapterCode\":\"" + chapterCode + "\",\"source\":\"chInfo_ch_url-https://2021003115672468.h5app" + ".alipay.com/www/atlasOcean.html\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                chapterCode == null ? "" : chapterCode);
    }

    public static String queryMiscInfo() {
        return call("alipay.antocean.ocean.h5.queryMiscInfo",
                "[{\"queryBizTypes" + "\":[\"HOME_TIPS_REFRESH\"],\"source\":\"chInfo_ch_appcenter__chsub_9patch\",\"uniqueId\":\"" + getUniqueId() + "\"}]", "");
    }

    public static String combineFish(String fishId) {
        return call("alipay.antocean.ocean.h5.combineFish",
                "[{\"fishId\":\"" + fishId + "\",\"source\":\"ANT_FOREST\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                fishId == null ? "" : fishId);
    }

    public static String collectEnergy(String bubbleId, String userId) {
        return call("alipay.antmember.forest.h5.collectEnergy",
                "[{\"bubbleIds\":[" + bubbleId + "],\"channel\":\"ocean\",\"source\":\"ANT_FOREST\",\"uniqueId\":\"" + getUniqueId() + "\",\"userId\":\"" + userId + "\",\"version\":\"" + VERSION + "\"}]",
                userId == null ? "" : userId);
    }

    /**
     * 收取鱼被点赞的能量（鱼被赞气泡，每个1g）
     */
    public static String collectFishAppraiseEnergy(String bubbleIds, String userId) {
        return call("alipay.antmember.forest.h5.collectEnergy",
                "[{\"bizType\":\"yubeizan\",\"bubbleIds\":[" + bubbleIds + "],\"channel\":\"aifish\",\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\",\"userId\":\"" + userId + "\"}]",
                "yubeizan#" + (userId == null ? "" : userId));
    }

    public static String cleanFriendOcean(String userId) {
        return call("alipay.antocean.ocean.h5.cleanFriendOcean",
                "[{\"cleanedUserId\":\"" + userId + "\",\"source\":\"ANT_FOREST\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                userId == null ? "" : userId);
    }

    public static String queryFriendPage(String userId) {
        return call("alipay.antocean.ocean.h5.queryFriendPage",
                "[{\"friendUserId\":\"" + userId + "\",\"interactFlags\":\"T\",\"source\":\"ANT_FOREST\"," + "\"uniqueId\":\"" + getUniqueId() + "\",\"version\":\"" + VERSION + "\"}]",
                userId == null ? "" : userId);
    }

    public static String queryUserRanking() {
        return call("alipay.antocean.ocean.h5.queryUserRanking",
                "[{\"source\":\"ANT_FOREST" + "\",\"uniqueId\":\"" + getUniqueId() + "\"}]", "");
    }

    public static String fillUserFlag(String userIdList) {
        return call("alipay.antocean.ocean.h5.fillUserFlag",
                "[{\"source\":\"ANT_FOREST\",\"uniqueId\":\"" + getUniqueId() + "\",\"userIdList\":" + userIdList + "}]", "");
    }

    // 答题
    public static String getQuestion() {
        return call("com.alipay.reading.game.dada.openDailyAnswer.getQuestion",
                "[{\"activityId\":\"363\",\"dadaVersion\":\"1.3.0\",\"version\":1}]", "");
    }

    public static String record() {
        return call("com.alipay.reading.game.dada.mdap.record",
                "[{\"behavior\":\"visit\"," + "\"dadaVersion\":\"1.3.0\",\"version\":\"1\"}]", "");
    }

    public static String submitAnswer(String answer, String questionId) {
        return call("com.alipay.reading.game.dada.openDailyAnswer.submitAnswer",
                "[{\"activityId\":\"363\",\"answer\":\"" + StringUtil.escapeJson(answer) + "\",\"dadaVersion\":\"1.3.0\"," + "\"outBizId" + "\":\"ANTOCEAN_DATI_PINTU_722_new\",\"questionId\":\"" + StringUtil.escapeJson(questionId) + "\",\"version\"" +
                        "\":\"1\"}]",
                questionId == null ? "" : questionId);
    }

    // 制作万能拼图
    public static String exchangeProp(int exchangeNum, String propCode, String propType) {
        long timestamp = System.currentTimeMillis();
        return call("alipay.antocean.ocean.h5.exchangeProp",
                "[{\"bizNo\":\"" + timestamp + "\",\"exchangeNum\":\"" + exchangeNum + "\",\"propCode\":\"" + propCode + "\",\"propType\":\"" + propType + "\",\"source\":\"ANT_FOREST\",\"uniqueId\":\"" + getUniqueId() + "\"}]",
                (propCode == null ? "" : propCode) + "#" + exchangeNum);
    }

    public static String exchangeUniversalPiece(int exchangeNum) {
        return exchangeProp(exchangeNum, "UNIVERSAL_PIECE", "UNIVERSAL_PIECE");
    }

    // 使用万能拼图
    public static String queryFishList(int pageNum) {
        return call("alipay.antocean.ocean.h5.queryFishList",
                "[{\"combineStatus" + "\":\"UNOBTAINED\",\"needSummary\":\"Y\",\"pageNum\":" + pageNum + ",\"targetUserId\":\"\"," + "\"uniqueId\":\"" + getUniqueId() + "\"}]",
                "page=" + pageNum);
    }

    public static String usePropByType(String propCode, String propType, JSONArray assetsDetails) {
        String args = "[{\"assetsDetails\":" + assetsDetails + ",\"propCode\":\"" + propCode + "\",\"propType\":\"" + propType + "\",\"uniqueId\":\"" + getUniqueId() + "\"}]";
        return call("alipay.antocean.ocean.h5.usePropByType", args,
                (propCode == null ? "" : propCode) + "#" + (assetsDetails == null ? 0 : assetsDetails.length()));
    }

    public static String useUniversalPiece(JSONArray assetsDetails) {
        return usePropByType("UNIVERSAL_PIECE", "UNIVERSAL_PIECE", assetsDetails);
    }

    // ========== 摸鱼==========

    /**
     * 获取海洋状态
     */
    public static String antfishStatus() {
        return call("alipay.antaifish.h5.status",
                "[{\"source\":\"chInfo_ch_appcollect__chsub_my-recentlyUsed\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 获取海洋主页
     */
    public static String antfishHomepage() {
        return call("alipay.antaifish.h5.homepage",
                "[{\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 摸鱼（触摸鱼）
     */
    public static String drawFish(String imgId, String imgUrl) {
        return call("alipay.antaifish.h5.drawFish",
                "[{\"imgId\":\"" + imgId + "\",\"imgUrl\":\"" + imgUrl + "\",\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]",
                imgId == null ? "" : imgId);
    }

    //解救鱼
    public static String rescueFish() {
        return call("alipay.antaifish.h5.rescueFish",
                "[{\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 通知接口
     */
    public static String antfishNotice() {
        return call("alipay.antaifish.h5.notice",
                "[{\"noticeReqList\":[{\"extInfo\":\"\",\"needDetail\":true,\"noticeType\":\"fish_rescued_or_restored\"}],\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 清理心动小鱼被点赞红点
     */
    public static String antfishClearAppraiseNotice() {
        return call("alipay.antaifish.h5.notice.clear",
                "[{\"noticeTypeList\":[\"receive_new_appraise\"],\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 获取任务列表（场景：ANTAIFISH）
     */
    public static String antfishListTask() {
        return call("com.alipay.antieptask.listTaskopengreen",
                "[{\"extend\":{\"appMode\":\"normal\"},\"requestType\":\"RPC\",\"sceneCode\":\"ANTAIFISH\",\"source\":\"ANTAIFISH\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 完成任务
     */
    public static String antfishFinishTask(String taskType) {
        String outBizNo = taskType + "_" + RandomUtil.nextDouble();
        return call("com.alipay.antiep.finishTask",
                "[{\"outBizNo\":\"" + outBizNo + "\",\"requestType\":\"H5\",\"sceneCode\":\"ANTAIFISH\",\"source\":\"ANTAIFISH\",\"taskType\":\"" + taskType + "\"}]",
                "ANTAIFISH/" + (taskType == null ? "" : taskType));
    }

    /**
     * 领取任务奖励
     */
    public static String antfishReceiveTaskAward(String taskType) {
        return call("com.alipay.antieptask.receiveTaskAwardopengreen",
                "[{\"ignoreLimit\":false,\"requestType\":\"RPC\",\"sceneCode\":\"ANTAIFISH\",\"source\":\"ANTAIFISH\",\"taskType\":\"" + taskType + "\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]",
                taskType == null ? "" : taskType);
    }

    /**
     * 执行摸鱼（使用摸鱼次数）
     */
    public static String antfishTouchfish() {
        return call("alipay.antaifish.h5.touchfish",
                "[{\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 查询待评价的鱼列表（评价可得能量，每日有上限，响应里 appraiseRewardRemainNum 是剩余次数）
     */
    public static String antfishQueryNeedAppraiseFishList() {
        return call("alipay.antaifish.h5.queryNeedAppraiseFishList",
                "[{\"source\":\"ANT_OCEAN\",\"uniqueId\":\"" + getAntfishUniqueId() + "\"}]", "");
    }

    /**
     * 评价某条鱼（获得能量）
     * <p>{@code uniqueId} 为此接口专用格式：毫秒时间戳 + "_" + 8 位十六进制，与其它接口不同。
     */
    public static String antfishFishAppraise(String imageId, String seasonId, String targetUserId) {
        String uniqueId = System.currentTimeMillis() + "_" + String.format("%08x", RandomUtil.nextInt(0, Integer.MAX_VALUE));
        return call("alipay.antaifish.h5.fishAppraise",
                "[{\"appraiseType\":\"LIKE\",\"imageId\":\"" + imageId + "\",\"seasonId\":\"" + seasonId + "\",\"source\":\"ANT_OCEAN\",\"targetUserId\":\"" + targetUserId + "\",\"uniqueId\":\"" + uniqueId + "\"}]",
                (imageId == null ? "" : imageId) + "#" + (targetUserId == null ? "" : targetUserId));
    }
}
