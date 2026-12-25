package io.github.daqinshihuang.sesame.model.task.antSports;

import org.json.JSONObject;

import io.github.daqinshihuang.sesame.hook.ApplicationHook;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.model.task.antMember.MemberActionBudget;
import io.github.daqinshihuang.sesame.util.MessageUtil;

public class AntSportsRpcCall {
    private static final String chInfo = "ch_appcenter__chsub_9patch", timeZone = "Asia/Shanghai", version = "3.0.1" + ".2", alipayAppVersion = "0.0.852", cityCode = "330100", appId = "2021002116659397";

    /** 运动任务 RPC 版本号。 */
    public static final String VERSION = "3.0.1.2";

    // 运动任务查询
    // {"apiVersion":"energy","canAddHome":false,"chInfo":"medical_health","clientAuthStatus":"not_support",
    // "clientOS":"android","features":["DAILY_STEPS_RANK_V2","STEP_BATTLE","CLUB_HOME_CARD","NEW_HOME_PAGE_STATIC",
    // "CLOUD_SDK_AUTH","STAY_ON_COMPLETE","EXTRA_TREASURE_BOX","NEW_HOME_PAGE_STATIC","SUPPORT_AI","SUPPORT_TAB3",
    // "SUPPORT_FLYRABBIT","SUPPORT_NEW_MATCH","EXTERNAL_ADVERTISEMENT_TASK","PROP","PROPV2","ASIAN_GAMES"],
    // "topTaskId":""}
    public static String queryCoinTaskPanel() {
        String args = "[{\"apiVersion\":\"energy\",\"canAddHome\":false,\"chInfo\":\"medical_health\"," + "\"clientAuthStatus\":\"not_support\",\"clientOS\":\"android\",\"features\":[\"DAILY_STEPS_RANK_V2\"," + "\"STEP_BATTLE\",\"CLUB_HOME_CARD\",\"NEW_HOME_PAGE_STATIC\",\"CLOUD_SDK_AUTH\"," +
                      "\"STAY_ON_COMPLETE\"," + "\"EXTRA_TREASURE_BOX\",\"NEW_HOME_PAGE_STATIC\",\"SUPPORT_AI\"," + "\"SUPPORT_TAB3\"," + "\"SUPPORT_FLYRABBIT\",\"SUPPORT_NEW_MATCH\",\"EXTERNAL_ADVERTISEMENT_TASK\"," + "\"PROP\",\"PROPV2\"," + "\"ASIAN_GAMES\"],\"topTaskId\":\"\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthCoinTaskRpc" + ".queryCoinTaskPanel", args, "");
    }
    
    public static String signUpTask(String taskId) {
        String args = "[{\"taskId\":\"" + taskId + "\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthCoinTaskRpc.signUpTask", args, "taskId=" + taskId);
    }
    
    // {"apiVersion":"energy","bizNo":"1760803446912-b3612450-6d3b-485e-a8d1-167f8372940e","taskAction":"SHOW_AD",
    // "taskId":"AP19300697","taskType":"AD_TASK"}
    public static String completeTask(String taskAction, String taskId) {
        String args = "[{\"taskAction\":\"" + taskAction + "\",\"taskId\":\"" + taskId + "\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthCoinTaskRpc.completeTask", args, "taskAction=" + taskAction + "|" + "taskId=" + taskId);
    }
    
    public static String duublecompleteTask(String bizNo, String taskAction, String taskId) {
        String args = "[{\"apiVersion\":\"energy\",\"bizNo\":\"" + bizNo + "\",\"taskAction\":\"" + taskAction + "\"," + "\"taskId\":\"" + taskId + "\",\"taskType\":\"AD_TASK\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthCoinTaskRpc.completeTask", args, "bizNo=" + bizNo + "|" + "taskAction=" + taskAction + "|" + "taskId=" + taskId);
    }
    
    public static String signInCoinTask() {
        String args = "[{\"operatorType\":\"signIn\"}]";
        // String args = "[{\"apiVersion\":\"energy\",\"operatorType\":\"query\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthCoinTaskRpc.signInCoinTask", args, "");
    }
    
    // {"apiVersion":"energy","bubbleId":"","canAddHome":false,"chInfo":"ch_shouquan_shouye",
    // "clientAuthStatus":"not_support","clientOS":"android","distributionChannel":"",
    // "features":["DAILY_STEPS_RANK_V2","STEP_BATTLE","CLUB_HOME_CARD","NEW_HOME_PAGE_STATIC","CLOUD_SDK_AUTH",
    // "STAY_ON_COMPLETE","EXTRA_TREASURE_BOX","NEW_HOME_PAGE_STATIC","SUPPORT_AI","SUPPORT_TAB3",
    // "SUPPORT_FLYRABBIT","SUPPORT_NEW_MATCH","EXTERNAL_ADVERTISEMENT_TASK","PROP","PROPV2","ASIAN_GAMES"],
    // "outBizNo":""}
    public static String queryCoinBubbleModule() {
        String args = "[{\"apiVersion\":\"energy\",\"bubbleId\":\"\",\"canAddHome\":false," + "\"chInfo" + "\":\"ch_shouquan_shouye\",\"clientAuthStatus\":\"not_support\",\"clientOS\":\"android\"," + "\"distributionChannel\":\"\",\"features\":[\"DAILY_STEPS_RANK_V2\",\"STEP_BATTLE\"," +
                      "\"CLUB_HOME_CARD\",\"NEW_HOME_PAGE_STATIC\",\"CLOUD_SDK_AUTH\",\"STAY_ON_COMPLETE\"," + "\"EXTRA_TREASURE_BOX\",\"NEW_HOME_PAGE_STATIC\",\"SUPPORT_AI\",\"SUPPORT_TAB3\"," + "\"SUPPORT_FLYRABBIT\",\"SUPPORT_NEW_MATCH\",\"EXTERNAL_ADVERTISEMENT_TASK\",\"PROP\",\"PROPV2\"," +
                      "\"ASIAN_GAMES\"],\"outBizNo\":\"\"}]";
        return call("com.alipay.sportshealth.biz.rpc.sportsHealthHomeRpc" + ".queryEnergyBubbleModule", args, "");
    }
    
    /*
        public static String receiveCoinAsset(String assetId, int coinAmount) {
            // "tracertPos": "首页金币收集" "任务面板"
            String args = "[{\"assetId\":\"" + assetId + "\",\"coinAmount\":" + coinAmount + "}]";
            return ApplicationHook.requestString("com.alipay.sportshealth.biz.rpc.SportsHealthCoinCenterRpc
            .receiveCoinAsset", args);
        }
    */
    public static String receiveCoinAsset(String assetId) {
        
        String args = "[{\"apiVersion\":\"energy\",\"chInfo\":\"medical_health\",\"clientOS\":\"android\"," + "\"features\":[\"DAILY_STEPS_RANK_V2\",\"STEP_BATTLE\",\"CLUB_HOME_CARD\",\"NEW_HOME_PAGE_STATIC\"," + "\"CLOUD_SDK_AUTH\",\"STAY_ON_COMPLETE\",\"EXTRA_TREASURE_BOX\"," +
                      "\"NEW_HOME_PAGE_STATIC\"," + "\"SUPPORT_AI\",\"SUPPORT_TAB3\",\"SUPPORT_FLYRABBIT\",\"SUPPORT_NEW_MATCH\"," + "\"EXTERNAL_ADVERTISEMENT_TASK\",\"PROP\",\"PROPV2\",\"ASIAN_GAMES\"]," + "\"medEnergyBallInfoRecordIds\":[\"" + assetId + "\"],\"pickAllEnergyBall\":false," +
                      "\"source\":\"SPORT\"}]";
        return call("com.alipay.neverland.biz.rpc.pickBubbleTaskEnergy", args, "assetId=" + assetId);
    }
    
    public static String pickAllEnergyBall() {
        String args = "[{\"apiVersion\":\"energy\",\"chInfo\":\"ch_shouquan_shouye\",\"clientOS\":\"android\"," + "\"features\":[\"DAILY_STEPS_RANK_V2\",\"STEP_BATTLE\",\"CLUB_HOME_CARD\",\"NEW_HOME_PAGE_STATIC\"," + "\"CLOUD_SDK_AUTH\",\"STAY_ON_COMPLETE\",\"EXTRA_TREASURE_BOX\"," +
                      "\"NEW_HOME_PAGE_STATIC\"," + "\"SUPPORT_AI\",\"SUPPORT_TAB3\",\"SUPPORT_FLYRABBIT\",\"SUPPORT_NEW_MATCH\"," + "\"EXTERNAL_ADVERTISEMENT_TASK\",\"PROP\",\"PROPV2\",\"ASIAN_GAMES\"]," + "\"medEnergyBallInfoRecordIds\":[],\"pickAllEnergyBall\":true,\"source\":\"SPORT\"}]";
        return call("com.alipay.neverland.biz.rpc.pickBubbleTaskEnergy", args, "");
    }
    
    public static String queryDonateRecord() {
        String args = "[{\"pageIndex\":1,\"pageSize\":10}]";
        return call("alipay.antsports.walk.charity.queryDonateRecord", args, "");
    }
    
    public static String queryProjectList(int index) {
        String args = "[{\"index\":" + index + ",\"projectListUseVertical\":true}]";
        return call("alipay.antsports.walk.charity.queryProjectList", args, "index=" + index);
    }
    
    public static String queryProjectDetail(String projectId) {
        String args = "[{\"projectId\": \"" + projectId + "\"}]";
        return call("alipay.antsports.walk.charity.queryProjectDetail", args, "projectId=" + projectId);
    }
    
    public static String donate(int donateCharityCoin, String projectId) {
        String args = "[{\"donateCharityCoin\":" + donateCharityCoin + ",\"projectId\":\"" + projectId + "\"}]";
        return call("alipay.antsports.walk.charity.donate", args, "donateCharityCoin=" + donateCharityCoin + "|" + "projectId=" + projectId);
    }
    
    public static String queryWalkStep() {
        String args = "[{\"appId\":\"healthstep\",\"bizId\":\"donation\",\"chInfo\":\"h5_donation_healthstep\",\"timeZone\":\"Asia/Shanghai\"}]";
        return call("alipay.antsports.steps.query", args, "");
    }
    
    public static String walkDonateSignInfo(int count) {
        return call("alipay.charity.mobile.donate.walk.walkDonateSignInfo", "[{\"needDonateAction\":false,\"source\":\"walkDonateHome\",\"steps\":" + count + ",\"timezoneId" + "\":\"" + timeZone + "\"}]", "count=" + count);
    }
    
    public static String donateWalkHome(int steps) {
        String args = "[{\"module\":\"3\",\"steps\":" + steps + ",\"timezoneId\":\"" + timeZone + "\"}]";
        return call("alipay.charity.mobile.donate.walk.home", args, "steps=" + steps);
    }
    
    public static String donateExchangeRecord() {
        String args = "[{\"page\":1,\"pageSize\":10}]";
        return call("alipay.charity.mobile.donate.exchange.record", args, "");
    }
    
    //{"actId":"20160524001110000000000000001002","count":100000,"donateToken":"2088002795595507_1766240522284","timezoneId":"Asia/Shanghai","ver":"0"}]}
    public static String donateWalkExchange(String actId, int count, String donateToken) {
        return call("alipay.charity.mobile.donate.walk.exchange", "[{\"actId\":\"" + actId + "\",\"count\":" + count + ",\"donateToken\":\"" + donateToken + "\"," + "\"timezoneId\":\"" + timeZone + "\",\"ver\":0}]", "actId=" + actId + "|" + "count=" + count + "|" + "donateToken=" + donateToken);
    }
    
    /*
     * 新版 走路线
     */
    
    // 查询用户
    public static String queryUser() {
        return call("com.alipay.sportsplay.biz.rpc.walk.queryUser", "[{}]", "");
    }
    
    // 查询主题列表
    public static String queryThemeList() {
        return call("com.alipay.sportsplay.biz.rpc.walk.theme.queryThemeList", "[{}]", "");
    }
    
    // 查询世界地图
    public static String queryWorldMap(String themeId) {
        String args = "[{\"themeId\":\"" + themeId + "\"}]";
        return call("com.alipay.sportsplay.biz.rpc.walk.queryWorldMap", args, "themeId=" + themeId);
    }
    
    // 查询城市路线
    public static String queryCityPath(String cityId) {
        String args = "[{\"cityId\":\"" + cityId + "\"}]";
        return call("com.alipay.sportsplay.biz.rpc.walk.queryCityPath", args, "cityId=" + cityId);
    }
    
    // 查询路线
    public static String queryPath(String date, String pathId) {
        //String args = "[{\"date\":\"" + date + "\",\"pathId\":\"" + pathId + "\"}]";
        String args =
                "[{\"apiVersion\":\"energy\",\"chInfo\":\"medical_health\",\"clientOS\":\"android\",\"date\":\"" + date + "\",\"enableNewVersion\":true,\"features\":[\"DAILY_STEPS_RANK_V2\",\"STEP_BATTLE\",\"CLUB_HOME_CARD\",\"NEW_HOME_PAGE_STATIC\",\"CLOUD_SDK_AUTH\",\"STAY_ON_COMPLETE\"," +
                "\"EXTRA_TREASURE_BOX\",\"NEW_HOME_PAGE_STATIC\",\"SUPPORT_AI\",\"SUPPORT_TAB3\",\"SUPPORT_FLYRABBIT\",\"SUPPORT_NEW_MATCH\",\"EXTERNAL_ADVERTISEMENT_TASK\",\"PROP\",\"PROPV2\",\"ASIAN_GAMES\"],\"pathId\":\"" + pathId + "\",\"timezoneId\":\"" + timeZone + "\"}]";
        return call("com.alipay.sportsplay.biz.rpc.walk.queryPath", args, "date=" + date + "|" + "pathId=" + pathId);
    }
    
    public static String queryPathName(String pathId) {
        try {
            JSONObject jo = new JSONObject(queryPath(Log.getFormatDate(), pathId));
            if (MessageUtil.checkSuccess("queryPathName", jo)) {
                jo = jo.getJSONObject("data").getJSONObject("path");
                return jo.getString("name");
            }
        }
        catch (Throwable t) {
            Log.record("查询路线:[" + pathId + "]失败！");
            Log.record("查询路线:[" + pathId + "]失败！");
        }
        return null;
    }
    
    // 加入路线
    public static String joinPath(String pathId) {
        String args = "[{\"pathId\":\"" + pathId + "\"}]";
        return call("com.alipay.sportsplay.biz.rpc.walk.joinPath", args, "pathId=" + pathId);
    }
    
    // 行走路线
    public static String walkGo(String date, String pathId, int useStepCount) {
        String args = "[{\"date\":\"" + date + "\",\"pathId\":\"" + pathId + "\",\"useStepCount\":\"" + useStepCount + "\"}]";
        return call("com.alipay.sportsplay.biz.rpc.walk.go", args, "date=" + date + "|" + "pathId=" + pathId + "|" + "useStepCount=" + useStepCount);
    }
    
    public static String queryMailList() {
        String args = "[{\"mailType\":\"SYSTEM\",\"pageSize\":50,\"userMailStartIndex\":1}]";
        return call("alipay.antsports.walk.mail.queryMailList", args, "");
    }
    
    // 开启宝箱
    // eventBillNo = boxNo(WalkGo)
    public static String receiveEvent(String eventBillNo) {
        return call("com.alipay.sportsplay.biz.rpc.walk.receiveEvent", "[{\"eventBillNo" + "\":\"" + eventBillNo + "\"}]", "eventBillNo=" + eventBillNo);
    }
    
    // 查询路线奖励
    public static String queryPathReward(String pathId) {
        String args = "[{\"pathId\":\"" + pathId + "\"}]";
        return call("com.alipay.sportsplay.biz.rpc.walk.queryPathReward", args, "pathId=" + pathId);
    }
    
    /* 这个好像没用 */
    public static String exchangeSuccess(String exchangeId) {
        String args1 = "[{\"exchangeId\":\"" + exchangeId + "\",\"timezone\":\"GMT+08:00\",\"version\":\"" + version + "\"}]";
        return call("alipay.charity.mobile.donate.exchange.success", args1, "exchangeId=" + exchangeId);
    }
    
    /* 文体中心 */
    public static String userTaskGroupQuery(String groupId) {
        return call("alipay.tiyubiz.sports.userTaskGroup.query", "[{\"cityCode\":\"" + cityCode + "\",\"groupId\":\"" + groupId + "\"}]", "groupId=" + groupId);
    }
    
    public static String userTaskComplete(String bizType, String taskId) {
        return call("alipay.tiyubiz.sports.userTask.complete", "[{\"bizType\":\"" + bizType + "\",\"cityCode\":\"" + cityCode + "\",\"completedTime\":" + System.currentTimeMillis() + ",\"taskId\":\"" + taskId + "\"}]", "bizType=" + bizType + "|" + "taskId=" + taskId);
    }
    
    public static String userTaskRightsReceive(String taskId, String userTaskId) {
        return call("alipay.tiyubiz.sports.userTaskRights.receive", "[{\"taskId\":\"" + taskId + "\",\"userTaskId\":\"" + userTaskId + "\"}]", "taskId=" + taskId + "|" + "userTaskId=" + userTaskId);
    }
    
    public static String queryAccount() {
        return call("alipay.tiyubiz.user.asset.query.account", "[{\"accountType" + "\":\"TIYU_SEED\"}]", "");
    }
    
    public static String queryRoundList() {
        return call("alipay.tiyubiz.wenti.walk.queryRoundList", "[{}]", "");
    }
    
    public static String participate(int bettingPoints, String InstanceId, String ResultId, String roundId) {
        return call("alipay.tiyubiz.wenti.walk.participate", "[{\"bettingPoints\":" + bettingPoints + ",\"guessInstanceId\":\"" + InstanceId + "\",\"guessResultId" + "\":\"" + ResultId + "\",\"newParticipant\":false,\"roundId\":\"" + roundId + "\"," + "\"stepTimeZone" +
                                                                                      "\":\"" + timeZone + "\"}]", "bettingPoints=" + bettingPoints + "|" + "InstanceId=" + InstanceId + "|" + "ResultId=" + ResultId + "|" + "roundId=" + roundId);
    }
    
    public static String pathFeatureQuery() {
        return call("alipay.tiyubiz.path.feature.query", "[{\"appId\":\"" + appId + "\"," + "\"features\":[\"USER_CURRENT_PATH_SIMPLE\"],\"sceneCode\":\"wenti_shijiebei\"}]", "");
    }
    
    public static String pathMapJoin(String pathId) {
        return call("alipay.tiyubiz.path.map.join", "[{\"appId\":\"" + appId + "\",\"pathId" + "\":\"" + pathId + "\"}]", "pathId=" + pathId);
    }
    
    public static String pathMapHomepage(String pathId) {
        return call("alipay.tiyubiz.path.map.homepage", "[{\"appId\":\"" + appId + "\"," + "\"pathId\":\"" + pathId + "\"}]", "pathId=" + pathId);
    }
    
    public static String stepQuery(String countDate, String pathId) {
        return call("alipay.tiyubiz.path.map.step.query", "[{\"appId\":\"" + appId + "\"," + "\"countDate\":\"" + countDate + "\",\"pathId\":\"" + pathId + "\",\"timeZone\":\"" + timeZone + "\"}]", "countDate=" + countDate + "|" + "pathId=" + pathId);
    }
    
    public static String tiyubizGo(String countDate, int goStepCount, String pathId, String userPathRecordId) {
        return call("alipay.tiyubiz.path.map.go",
                "[{\"appId\":\"" + appId + "\",\"countDate" + "\":\"" + countDate + "\",\"goStepCount\":" + goStepCount + ",\"pathId\":\"" + pathId + "\"," + "\"timeZone\":\"" + timeZone + "\",\"userPathRecordId\":\"" + userPathRecordId + "\"}]", "countDate=" + countDate + "|" + "goStepCount=" + goStepCount + "|" + "pathId=" + pathId + "|" + "userPathRecordId=" + userPathRecordId);
    }
    
    public static String rewardReceive(String pathId, String userPathRewardId) {
        return call("alipay.tiyubiz.path.map.reward.receive", "[{\"appId\":\"" + appId + "\",\"pathId\":\"" + pathId + "\",\"userPathRewardId\":\"" + userPathRewardId + "\"}]", "pathId=" + pathId + "|" + "userPathRewardId=" + userPathRewardId);
    }
    
    /* 抢好友大战 */
    public static String queryClubHome() {
        return call("alipay.antsports.club.home.queryClubHome", "[{\"apiVersion\":\"energy" + "\",\"chInfo\":\"healthstep\",\"timeZone\":\"" + timeZone + "\"}]", "");
    }
    
    public static String queryClubRoom(String roomId) {
        String args = "[{\"apiVersion\":\"energy\",\"chInfo\":\"healthstep\",\"roomId\":\"" + roomId + "\"}]";
        return call("alipay.antsports.club.trade.queryClubRoom", args, "roomId=" + roomId);
    }
    
    // 方法: com.alipay.neverland.biz.rpc.pickBubbleTaskEnergy
    // 芝麻粒：{"apiVersion":"energy","medEnergyBallInfoRecordIds":["a52eddef2cdb6e7242d285ddcde9c6c9"],
    // "pickAllEnergyBall":false,"source":"SPORT"}
    // {"apiVersion":"energy","chInfo":"medical_health","clientOS":"android","features":["DAILY_STEPS_RANK_V2",
    // "STEP_BATTLE","CLUB_HOME_CARD","NEW_HOME_PAGE_STATIC","CLOUD_SDK_AUTH","STAY_ON_COMPLETE",
    // "EXTRA_TREASURE_BOX","NEW_HOME_PAGE_STATIC","SUPPORT_AI","SUPPORT_TAB3","SUPPORT_FLYRABBIT",
    // "SUPPORT_NEW_MATCH","EXTERNAL_ADVERTISEMENT_TASK","PROP","PROPV2","ASIAN_GAMES"],
    // "medEnergyBallInfoRecordIds":["b28ecff68be22424bacaab41a5803706"],"pickAllEnergyBall":false,"source":"SPORT"}
    public static String collectBubble(String bubbleId) {
        return call("com.alipay.neverland.biz.rpc.pickBubbleTaskEnergy", "[{\"apiVersion" + "\":\"energy\",\"medEnergyBallInfoRecordIds\":[\"" + bubbleId + "\"],\"pickAllEnergyBall\":false," + "\"source\":\"SPORT\"}]", "bubbleId=" + bubbleId);
    }
    
    // [{"apiVersion":"energy","chInfo":"healthstep"}]
    public static String queryTrainItem() {
        return call("alipay.antsports.club.train.queryTrainItem", "[{\"apiVersion\":\"energy" + "\",\"chInfo\":\"healthstep\"}]", "");
    }
    
    // 方法: alipay.antsports.club.train.trainMember
    // 参数:[{"apiVersion":"energy","chInfo":"healthstep","itemType":"yangko","memberId":"cm0000002088842214318540",
    // "originBossId":"2088842214318540"}]}
    public static String DoubletrainMember(String itemType, String bizId, String memberId, String originBossId) {
        return call("alipay.antsports.club.train.trainMember", "[{\"apiVersion\":\"energy\"," + "\"bizId\":\"" + bizId + "\",\"chInfo\":\"healthstep\",\"itemType\":\"" + itemType + "\",\"memberId" + "\":\"" + memberId + "\",\"originBossId\":\"" + originBossId + "\"}]", "itemType=" + itemType + "|" + "bizId=" + bizId + "|" + "memberId=" + memberId + "|" + "originBossId=" + originBossId);
    }
    
    public static String trainMember(String itemType, String memberId, String originBossId) {
        return call("alipay.antsports.club.train.trainMember", "[{\"apiVersion\":\"energy\"," + "\"chInfo\":\"healthstep\",\"itemType\":\"" + itemType + "\",\"memberId\":\"" + memberId + "\"," + "\"originBossId\":\"" + originBossId + "\"}]", "itemType=" + itemType + "|" + "memberId=" + memberId + "|" + "originBossId=" + originBossId);
    }
    
    // {"apiVersion":"energy","bizNo":"67e538d7d031542ddcbfcda7dcb9effc","taskAction":"SHOW_AD",
    // "taskId":"AP16235854","taskType":"AD_TASK"}
    public static String completeTask(String bizId) {
        return call("alipay.antsports.club.train.trainMember", "[{\"apiVersion\":\"energy\"," + "\"bizNo\":\"" + bizId + "\",\"taskAction\":\"SHOW_AD\",\"taskId\":\"AP16235854\"," + "\"taskType" + "\":\"AD_TASK\"}]", "bizId=" + bizId);
    }
    
    public static String queryMemberPriceRankingEnergy(int coinBalance) {
        String args = "[{\"apiVersion\":\"energy\",\"buyMember\":true,\"chInfo\":\"healthstep\",\"coinBalance\":\"" + coinBalance + "\"}]";
        return call("alipay.antsports.club.ranking.queryMemberPriceRanking", args, "coinBalance=" + coinBalance);
    }
    
    // alipay.antsports.club.trade.queryClubMember
    // [{"apiVersion":"energy","chInfo":"healthstep","memberId":"cm0000002088842214318540",
    // "originBossId":"2088842214318540"}]}
    public static String queryClubMember(String memberId, String originBossId) {
        return call("alipay.antsports.club.trade.queryClubMember", "[{\"apiVersion" + "\":\"energy\",\"chInfo\":\"healthstep\",\"memberId\":\"" + memberId + "\",\"originBossId\":\"" + originBossId + "\"}]", "memberId=" + memberId + "|" + "originBossId=" + originBossId);
    }
    
    public static String buyMember(String currentBossId, String memberId, String originBossId, JSONObject priceInfo, String roomId) {
        String requestData = "[{\"apiVersion\":\"energy\",\"chInfo\":\"healthstep\",\"currentBossId\":\"" + currentBossId + "\"," + "\"memberId\":\"" + memberId + "\",\"originBossId\":\"" + originBossId + "\",\"priceInfo\":" + priceInfo + ",\"roomId\":\"" + roomId + "\"}]";
        return call("alipay.antsports.club.trade.buyMember", requestData, "currentBossId=" + currentBossId + "|" + "memberId=" + memberId + "|" + "originBossId=" + originBossId + "|" + "roomId=" + roomId);
    }
    
    // 运动币兑好礼
    public static String queryItemDetail(String itemId) {
        String arg = "[{\"itemId\":\"" + itemId + "\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthItemCenterRpc" + ".queryItemDetail", arg, "itemId=" + itemId);
    }
    
    public static String exchangeItem(String itemId, int coinAmount) {
        String arg = "[{\"coinAmount\":" + coinAmount + ",\"itemId\":\"" + itemId + "\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthItemCenterRpc.exchangeItem", arg, "itemId=" + itemId + "|" + "coinAmount=" + coinAmount);
    }
    
    public static String queryExchangeRecordPage(String exchangeRecordId) {
        String arg = "[{\"exchangeRecordId\":\"" + exchangeRecordId + "\"}]";
        return call("com.alipay.sportshealth.biz.rpc.SportsHealthItemCenterRpc" + ".queryExchangeRecordPage", arg, "exchangeRecordId=" + exchangeRecordId);
    }
    
    //悦动健康岛
    public static String receiveSpecialPrize(String sceneType) {
        String arg = "[{\"sceneType\":\"" + sceneType + "\"}]";
        return call("com.alipay.neverland.biz.rpc.receiveSpecialPrize", arg, "sceneType=" + sceneType);
    }
    
    public static String takeSign() {
        String arg = "[{\"signType\":3,\"source\":\"jkdprizesign\"}]";
        return call("com.alipay.neverland.biz.rpc.takeSign", arg, "");
    }
    
    public static String neverlandtaskReceive(String arg) {
        return call("com.alipay.neverland.biz.rpc.taskReceive", arg, "");
    }
    
    public static String neverlandtaskSend(String arg) {
        return call("com.alipay.neverland.biz.rpc.taskSend", arg, "");
    }
    
    public static String neverlandwalkGrid(String branchId, String mapId) {
        String arg = "[{\"branchId\":\"" + branchId + "\",\"drilling\":false,\"mapId\":\"" + mapId + "\"}]";
        return call("com.alipay.neverland.biz.rpc.walkGrid", arg, "branchId=" + branchId + "|" + "mapId=" + mapId);
    }
    
    public static String neverlandenergyReceive(String arg) {
        return call("com.alipay.neverland.biz.rpc.energyReceive", arg, "");
    }
    
    public static String offlineAward() {
        String arg = "[{\"isAdvertisement\":true}]";
        return call("com.alipay.neverland.biz.rpc.offlineAward", arg, "");
    }
    
    //方法有重名
    public static String neverlandpickBubbleTaskEnergy(String recordId) {
        String arg = "[{\"medEnergyBallInfoRecordIds\":[\"" + recordId + "\"],\"pickAllEnergyBall\":false}]";
        return call("com.alipay.neverland.biz.rpc.pickBubbleTaskEnergy", arg, "recordId=" + recordId);
    }
    
    public static String queryBaseinfo() {
        String arg = "[{}]";
        return call("com.alipay.neverland.biz.rpc.queryBaseinfo", arg, "");
    }
    
    public static String queryBubbleTask() {
        String arg = "[{\"sportsAuthed\":true}]";
        return call("com.alipay.neverland.biz.rpc.queryBubbleTask", arg, "");
    }

    public static String queryMapInfo(String branchId, String mapId) {
        String arg = "[{\"branchId\":\"" + branchId + "\",\"drilling\":false,\"mapId\":\"" + mapId + "\"}]";
        return call("com.alipay.neverland.biz.rpc.queryMapInfo", arg, "branchId=" + branchId + "|" + "mapId=" + mapId);
    }
    
    public static String querySign() {
        String arg = "[{\"source\":\"jkdprizesign\"}]";
        return call("com.alipay.neverland.biz.rpc.querySign", arg, "");
    }

    // 悦动健康岛地图详情(含能量进度/建筑阶段)
    public static String queryMapInfoNew(String branchId, String mapId) {
        String arg = "[{\"branchId\":\"" + branchId + "\",\"mapId\":\"" + mapId + "\",\"source\":\"ch_toufang__yundongshouye\"}]";
        return call("com.alipay.neverland.biz.rpc.queryMapInfoNew", arg, "branchId=" + branchId + "|" + "mapId=" + mapId);
    }

    // 俱乐部身价榜（抢好友信息记录用）
    public static String queryMemberPriceRanking() {
        return call("alipay.antsports.club.ranking.queryMemberPriceRanking", "[{\"apiVersion\":\"energy\",\"buyMember\":false,\"chInfo\":\"as-account-home-friends\"}]", "");
    }
    
    public static String queryTaskCenter() {
        String arg = "[{\"isAdvertisement\":true}]";
        return call("com.alipay.neverland.biz.rpc.queryTaskCenter", arg, "");
    }
    
    public static String queryTaskInfo() {
        String arg = "[{\"source\":\"health-island\",\"type\":\"LIGHT_FEEDS_TASK\"}]";
        return call("com.alipay.neverland.biz.rpc.queryTaskInfo", arg, "");
    }
    
    public static String queryUserAccount() {
        String arg = "[{}]";
        return call("com.alipay.neverland.biz.rpc.queryUserAccount", arg, "");
    }
    
    public static String checkAuth() {
        String arg = "[{\"assetSceneList\":[\"AS_106240429002783499\"]}]";
        return call("alipay.antsigncenter.checkAuth", arg, "");
    }
    
    //requestData":[{"source":"jkdsportcard"}]
    public static String queryMapList() {
        String arg = "[{\"source\":\"jkdsportcard\"}]";
        return call("com.alipay.neverland.biz.rpc.queryMapList", arg, "");
    }
    
    //{"branchId":"MASTER","mapId":"MM120","source":"jkdsportcard"}
    public static String mapChooseFree(String branchId, String mapId) {
        String arg = "[{\"branchId\":\"" + branchId + "\",\"mapId\":\"" + mapId + "\",\"source\":\"jkdsportcard\"}]";
        return call("com.alipay.neverland.biz.rpc.mapChooseFree", arg, "branchId=" + branchId + "|" + "mapId=" + mapId);
    }
    
    //{"branchId":"MASTER","mapId":"MM125","multiNum":10,"source":"jkdsportcard"}
    public static String build(String branchId, String mapId, int multiNum) {
        String arg = "[{\"branchId\":\"" + branchId + "\",\"mapId\":\"" + mapId + "\",\"multiNum\":" + multiNum + ",\"source\":\"jkdsportcard\"}]";
        return call("com.alipay.neverland.biz.rpc.build", arg, "branchId=" + branchId + "|" + "mapId=" + mapId + "|" + "multiNum=" + multiNum);
    }
    
    //{"branchId":"MASTER","mapId":"MM125","multiNum":10,"source":"jkdsportcard"}
    public static String queryMapDetail(String mapId) {
        String arg = "[{\"mapId\":\"" + mapId + "\",\"source\":\"jkdsportcard\"}]";
        return call("com.alipay.neverland.biz.rpc.queryMapDetail", arg, "mapId=" + mapId);
    }
    
    //{"branchId":"MASTER","channel":"jkdsportcard","mapId":"MM125","rewardId":"GAME_BUILD_MM125_3_3_1","source":"jkdsportcard"}
    public static String mapChooseReward(String branchId, String mapId, String rewardId) {
        String arg = "[{\"branchId\":\"" + branchId + "\",\"channel\":\"jkdsportcard\",\"mapId\":\"" + mapId + "\",\"rewardId\":\"" + rewardId + "\",\"source\":\"jkdsportcard\"}]";
        return call("com.alipay.neverland.biz.rpc.mapChooseReward", arg, "branchId=" + branchId + "|" + "mapId=" + mapId + "|" + "rewardId=" + rewardId);
    }

    /** 悦动健康岛：查询红包碎片兑换模块（库存/目录） */
    public static String queryExchangeModule(String assetType, String source) {
        String arg = "[{\"assetType\":\"" + assetType + "\",\"source\":\"" + source + "\"}]";
        return call("com.alipay.neverland.biz.rpc.queryExchangeModule", arg, "assetType=" + assetType + "|" + "source=" + source);
    }

    /** 悦动健康岛：兑换红包碎片礼品 */
    public static String doMediumExchangePrize(String prizeId, String campId, String source) {
        String arg = "[{\"assetType\":\"RED_PACKAGE_PIECE\",\"prizeId\":\"" + prizeId + "\",\"campId\":\"" + campId + "\",\"source\":\"" + source + "\"}]";
        return call("com.alipay.neverland.biz.rpc.doMediumExchangePrize", arg, "prizeId=" + prizeId + "|" + "campId=" + campId + "|" + "source=" + source);
    }

    /**
     * 统一请求入口：先过闸门（熔断 / 同 key 尝试上限 / 分类每日预算），再发 RPC，
     * 响应按运动结果分级登记并节拍等待；闸门拒绝或异常返回 null。
     */
    private static String call(String api, String args, String detail) {
        String category = categoryOf(api, args);
        if (!SportsRequestGate.allow(requestKey(api, detail), category)) {
            return null;
        }
        String raw;
        try {
            raw = ApplicationHook.requestString(api, args);
        } catch (Throwable t) {
            SportsRequestGate.recordFailure();
            Log.record("运动中心RPC异常：" + api + "[" + t + "]");
            SportsRequestGate.sleep();
            return null;
        }
        SportsRequestGate.record(raw);
        SportsRequestGate.sleep();
        return raw;
    }

    /** 按接口路径归类到 {@code MemberActionBudget.CAT_SPORTS_*}。 */
    static String categoryOf(String api, String args) {
        String name = api == null ? "" : api;
        if (name.contains("SportsHealthCoinTaskRpc")) {
            return MemberActionBudget.CAT_SPORTS_TASK;
        }
        if (name.contains("SportsHealthItemCenterRpc")) {
            return MemberActionBudget.CAT_SPORTS_ITEM;
        }
        if (name.contains("walk.charity.") || name.contains("charity.mobile.donate.")) {
            return MemberActionBudget.CAT_SPORTS_DONATE;
        }
        if (name.contains("alipay.tiyubiz.")) {
            return MemberActionBudget.CAT_SPORTS_MAP;
        }
        if (name.contains("alipay.antsports.club.")) {
            return MemberActionBudget.CAT_SPORTS_CLUB;
        }
        if (name.contains("com.alipay.neverland.biz.rpc.")) {
            if (name.endsWith(".pickBubbleTaskEnergy")) {
                // 运动币首页气泡 / 一键收取属于主页链路；健康岛气泡另走 pickBubbleTaskEnergy，按参数区分
                String a = args == null ? "" : args;
                if (a.contains("\"source\":\"SPORT\"")) {
                    return MemberActionBudget.CAT_SPORTS_HOME;
                }
            }
            return MemberActionBudget.CAT_SPORTS_ISLAND;
        }
        if (name.contains("com.alipay.sportsplay.biz.rpc.walk.")
                || name.endsWith(".queryMailList") || name.endsWith("alipay.antsports.steps.query")) {
            return MemberActionBudget.CAT_SPORTS_WALK;
        }
        if (name.contains("sportsHealthHomeRpc")) {
            return MemberActionBudget.CAT_SPORTS_HOME;
        }
        return MemberActionBudget.CAT_SPORTS_OTHER;
    }

    /** requestKey = 接口路径 + 关键参数，用于同 key 单轮尝试上限。 */
    static String requestKey(String api, String detail) {
        String name = api == null ? "" : api;
        String d = detail == null ? "" : detail.trim();
        return d.isEmpty() ? name : name + "|" + d;
    }
}
