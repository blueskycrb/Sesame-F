package io.github.daqinshihuang.sesame.model.task.antForest;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

import io.github.daqinshihuang.sesame.model.normal.answerAI.AnswerAI;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.RandomUtil;
import io.github.daqinshihuang.sesame.util.Statistics;
import io.github.daqinshihuang.sesame.util.Status;


/**
 * 1V1 能量挑战：自动开启、查询对局、领取奖励。
 * <p>只依赖 RPC 与统计，不引用配置字段与收取运行态。
 */
public final class AntForestPvp {

    private static final String TAG = AntForestV2.class.getSimpleName();
    private static final String CHANGE_DEFENDER_FLAG = "Forest::pvpChangeDefender";

    /** 1V1 能量补给站竞猜范围：0 都启动，1 仅回收竞猜，2 仅黄金竞猜 */
    public static final int PVP_QUIZ_BOTH = 0;
    public static final int PVP_QUIZ_RECYCLE_ONLY = 1;
    public static final int PVP_QUIZ_GOLD_ONLY = 2;

    private AntForestPvp() {
    }

    /**
     * 查询 1V1 状态，未开启则自动开启。
     *
     * @return true=当前可参与（已开启或本次开启成功）
     */
    public static boolean updateUserConfigEnergyPvp() {
        try {
            String Str = AntForestRpcCall.queryUserTag();
            JSONObject Jo = new JSONObject(Str);
            if (!MessageUtil.checkResultCode(TAG, Jo)) {
                Log.record("queryUserTag 查询1V1状态返回异常");
                return false;
            }
            if (Jo.has("tagMap")) {
                JSONObject tagMap = Jo.getJSONObject("tagMap");
                if (!tagMap.has("energyPvp")) {
                    Log.record("查询1V1无状态返回[无法参加]若出现标识立马为大人开启");
                    return false;
                }
                String energyPvp = tagMap.getString("energyPvp");
                if (energyPvp.equals("Y")) {
                    return true;
                }
            }
            //自动开启挑战
            String updateStr = AntForestRpcCall.updateUserConfigEnergyPvp(true);
            JSONObject updateJo = new JSONObject(updateStr);
            if (!MessageUtil.checkResultCode(TAG, updateJo)) {
                Log.record("updateUserConfigEnergyPvp 返回异常");
            } else {
                Log.forest("比赛情况🆚1V1能量挑战成功开启");
                return true;
            }
            return false;
        } catch (Throwable th) {
            Log.err(TAG, "updateUserConfigEnergyPvp err:", th);
        }
        return false;
    }

    /** 查询 1V1 主页信息，有奖励顺手领取；开启回收竞猜时顺带作答。 */
    public static void queryPvpHomeInfo() {
        try {
            JSONObject jo = new JSONObject(AntForestRpcCall.queryPvpHomeInfo());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            if (jo.has("currentEnergyPvpBattleRecord")) {
                JSONObject currentEnergyPvpBattleRecord = jo.getJSONObject("currentEnergyPvpBattleRecord");
                //获取1v1比赛情况
                String attackerDisplayName = currentEnergyPvpBattleRecord.optString("attackerDisplayName");
                int attackerEnergy = currentEnergyPvpBattleRecord.optInt("attackerEnergy");
                int attackerWinCount = currentEnergyPvpBattleRecord.optInt("attackerWinCount");
                String battleType = currentEnergyPvpBattleRecord.optString("battleType");
                String defenderDisplayName = currentEnergyPvpBattleRecord.optString("defenderDisplayName");
                int defenderEnergy = currentEnergyPvpBattleRecord.optInt("defenderEnergy");
                int defenderWinCount = currentEnergyPvpBattleRecord.optInt("defenderWinCount");
                String battleStatus = currentEnergyPvpBattleRecord.optString("battleStatus");
                Log.record("比赛情况🆚" + battleType + "赛" + battleStatus + "[" + attackerDisplayName + "]" + attackerWinCount + "胜(" + attackerEnergy + "g)VS[" + defenderDisplayName + "]" + attackerWinCount + "胜(" + defenderEnergy + "g)");
                //领取奖励
                if (currentEnergyPvpBattleRecord.optBoolean("hasReward")) {
                    jo = new JSONObject(AntForestRpcCall.receivePvpRewards());
                    if (!MessageUtil.checkResultCode(TAG, jo)) {
                        return;
                    }
                    receiveRewards(jo);
                }
            }
        } catch (Throwable th) {
            Log.err(TAG, "queryPvpHomeInfo err:", th);
        }

    }

    /** 到最晚不敌时间后，若我方能量仍少于对手且持有换对手卡，则自动换一次对手。 */
    public static void changeDefenderIfNeeded(int latestChangeHour) {
        try {
            if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < latestChangeHour) {
                return;
            }
            if (Status.hasFlagToday(CHANGE_DEFENDER_FLAG)) {
                return;
            }
            JSONObject home = new JSONObject(AntForestRpcCall.queryPvpHomeInfo());
            if (!MessageUtil.checkResultCode(TAG, home)) {
                return;
            }
            if (!home.optBoolean("hasSwitchDefenderEntry", false)) {
                return;
            }
            JSONObject battleRecord = home.optJSONObject("currentEnergyPvpBattleRecord");
            if (battleRecord == null) {
                return;
            }
            if (!"PROGRESSING".equals(battleRecord.optString("battleStatus", ""))) {
                return;
            }
            String defenderId = battleRecord.optString("defenderId", "");
            int attackerEnergy = battleRecord.optInt("attackerEnergy", 0);
            int defenderEnergy = battleRecord.optInt("defenderEnergy", 0);
            if (defenderId.isEmpty() || attackerEnergy >= defenderEnergy) {
                return;
            }

            String propId = findChangeDefenderPropId();
            if (propId.isEmpty()) {
                return;
            }
            JSONObject consumeJo = new JSONObject(
                    AntForestRpcCall.consumePvpChangeDefenderProp(propId));
            if (!MessageUtil.checkResultCode(TAG, consumeJo)) {
                return;
            }
            Status.flagToday(CHANGE_DEFENDER_FLAG);
            Log.forest("1V1换对手🔄我方[" + attackerEnergy + "g]少于对手[" + defenderEnergy
                    + "g]，已使用换对手卡");

            ForestRequestGate.pause(3000L);
            JSONObject afterHome = new JSONObject(AntForestRpcCall.queryPvpHomeInfo());
            if (!MessageUtil.checkResultCode(TAG, afterHome)) {
                return;
            }
            JSONObject afterBattle = afterHome.optJSONObject("currentEnergyPvpBattleRecord");
            if (afterBattle == null) {
                return;
            }
            String newDefenderId = afterBattle.optString("defenderId", "");
            if (!newDefenderId.isEmpty()) {
                Log.forest("1V1换对手🔄新对手[" + afterBattle.optString("defenderDisplayName", "")
                        + "]" + afterBattle.optInt("defenderEnergy", 0) + "g");
            }
        } catch (Throwable th) {
            Log.err(TAG, "changeDefenderIfNeeded err:", th);
        }
    }

    private static String findChangeDefenderPropId() throws JSONException {
        JSONObject jo = new JSONObject(AntForestRpcCall.queryPvpChangeDefenderPropList());
        if (!MessageUtil.checkResultCode(TAG, jo)) {
            return "";
        }
        JSONArray propList = jo.optJSONArray("forestPropVOList");
        if (propList == null) {
            return "";
        }
        for (int i = 0; i < propList.length(); i++) {
            JSONObject prop = propList.optJSONObject(i);
            if (prop == null) {
                continue;
            }
            if (!"pvpChangeDefenderCard".equals(prop.optString("propGroup", ""))) {
                continue;
            }
            if (prop.optInt("holdsNum", 0) <= 0) {
                continue;
            }
            JSONArray propIdList = prop.optJSONArray("propIdList");
            if (propIdList == null || propIdList.length() == 0) {
                continue;
            }
            String propId = propIdList.optString(0, "");
            if (!propId.isEmpty()) {
                return propId;
            }
        }
        return "";
    }

    /** 检查并领取 1V1 待领奖励。 */
    public static void receivePvpRewards() {
        try {
            JSONObject jo = new JSONObject(AntForestRpcCall.checkRewardqueryMiscInfo());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            if (jo.has("combineHandlerVOMap")) {
                JSONObject combineHandlerVOMap = jo.getJSONObject("combineHandlerVOMap");
                if (combineHandlerVOMap.has("energyPvpInfo")) {
                    JSONObject energyPvpInfo = combineHandlerVOMap.getJSONObject("energyPvpInfo");
                    //领取奖励
                    if (energyPvpInfo.optBoolean("hasReward")) {
                        jo = new JSONObject(AntForestRpcCall.receivePvpRewards());
                        if (!MessageUtil.checkResultCode(TAG, jo)) {
                            return;
                        }
                        receiveRewards(jo);
                    }
                }
            }
        } catch (Throwable th) {
            Log.err(TAG, "receivePvpRewards err:", th);
        }
    }

    /** 两处领奖返回结构一致，抽出一份避免重复。调用点都在 try 块内，异常直接上抛。 */
    private static void receiveRewards(JSONObject jo) throws JSONException {
        if (!jo.has("receivedRewards")) {
            return;
        }
        JSONArray receivedRewards = jo.getJSONArray("receivedRewards");
        for (int i = 0; i < receivedRewards.length(); i++) {
            if (ForestRequestGate.isStopped()) {
                break;
            }
            JSONObject reward = receivedRewards.getJSONObject(i);
            String rewardName = reward.getString("rewardName");
            String rewardType = reward.getString("rewardType");
            if ("energy".equals(rewardType)) {
                int energy = reward.getInt("energy");
                Log.forest("领取奖励🎖️1V1[" + rewardName + "]");
                Statistics.addData(Statistics.DataType.COLLECTED, energy);
            } else {
                Log.forest("领取奖励🎖️1V1[" + rewardName + "]");
            }
        }
    }

    /**
     * 没有进行中的对战时发起匹配。每天最多一次，避免连续请战。
     */
    public static void matchPvpIfIdle() {
        try {
            if (Status.hasFlagToday("forest::pvpMatch")) {
                return;
            }
            JSONObject jo = new JSONObject(AntForestRpcCall.queryPvpHomeInfo());
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            JSONObject current = jo.optJSONObject("currentEnergyPvpBattleRecord");
            String status = current == null ? "" : current.optString("battleStatus");
            if (current != null && status.length() > 0 && !"FINISHED".equals(status)) {
                return;
            }
            JSONObject matchJo = new JSONObject(AntForestRpcCall.matchEnergyChallenge());
            Status.flagToday("forest::pvpMatch");
            if (!MessageUtil.checkResultCode(TAG, matchJo)) {
                Log.record("森林比赛🆚匹配未成功，明日再试");
                return;
            }
            Log.forest("森林比赛🆚已发起1V1匹配");
            queryPvpBattleRecords();
        } catch (Throwable th) {
            Log.err(TAG, "matchPvpIfIdle err:", th);
        }
    }

    /** 打印最近 3 场战绩 */
    private static void queryPvpBattleRecords() {
        try {
            JSONObject jo = new JSONObject(AntForestRpcCall.queryPvpBattleRecords(3));
            if (!MessageUtil.checkResultCode(TAG, jo)) {
                return;
            }
            JSONArray records = jo.optJSONArray("battleRecords");
            if (records == null || records.length() == 0) {
                return;
            }
            int win = 0;
            for (int i = 0; i < records.length(); i++) {
                if (ForestRequestGate.isStopped()) {
                    break;
                }
                JSONObject record = records.optJSONObject(i);
                if (record != null && record.optBoolean("attackerWin", false)) {
                    win++;
                }
            }
            Log.record("森林比赛🆚最近" + records.length() + "场" + win + "胜");
        } catch (Throwable th) {
            Log.err(TAG, "queryPvpBattleRecords err:", th);
        }
    }

    /**
     * 1V1 能量补给站·竞猜（回收竞猜 / 黄金竞猜）：
     * pvp 首页取广告位 → 按设置只跑其中一个或两个都跑 → 取题 → AI答/百度搜索选答案 →
     * 提交 answerId → 触发奖品后按业务号回查结果。
     *
     * @param mode 0 都启动 / 1 仅回收竞猜 / 2 仅黄金竞猜
     */
    public static void pvpQuiz(int mode) {
        boolean wantRecycle = mode != PVP_QUIZ_GOLD_ONLY;
        boolean wantGold = mode != PVP_QUIZ_RECYCLE_ONLY;
        if (!wantRecycle && !wantGold) {
            return;
        }
        try {
            JSONObject homeResp = MessageUtil.newJSONObject(AntForestRpcCall.queryPvpHomeInfo());
            if (!MessageUtil.checkResultCode(TAG, homeResp)) {
                return;
            }
            JSONObject home = pvpUnwrap(homeResp);
            JSONObject slot = home.optJSONObject("quizAdSlotInfo");
            if (slot == null) {
                Log.i(TAG, "1V1竞猜入口未下发");
                return;
            }
            String adSlotId = slot.optString("adSlotId", "");
            if (adSlotId.isEmpty()) {
                Log.record("森林比赛🆚竞猜入口不完整#adSlotId=" + adSlotId);
                return;
            }
            JSONArray adIdList = slot.optJSONArray("adIdList");
            JSONObject displayConfig = slot.optJSONObject("displayConfig");
            String defaultAdId = slot.optString("defaultAdId", "");
            if (wantRecycle) {
                String recycleAdId = findPvpQuizAdId(adIdList, displayConfig, defaultAdId, false);
                if (recycleAdId.isEmpty()) {
                    Log.i(TAG, "1V1回收竞猜入口未下发");
                } else {
                    runPvpQuiz(home, adSlotId, recycleAdId, "回收竞猜", "forest::pvpQuiz");
                }
            }
            if (wantGold) {
                String goldAdId = findPvpQuizAdId(adIdList, displayConfig, "", true);
                if (goldAdId.isEmpty() && home.optBoolean("hitGoldGuess", false)) {
                    goldAdId = "BANNER#PVP_GOLD_GUESS";
                }
                if (goldAdId.isEmpty()) {
                    Log.i(TAG, "1V1黄金竞猜入口未下发");
                } else {
                    runPvpGoldQuiz(home, adSlotId, goldAdId, "forest::pvpGoldQuiz");
                }
            }
        } catch (Throwable th) {
            Log.err(TAG, "pvpQuiz err:", th);
        }
    }

    /** 从广告位列表里挑回收竞猜 / 黄金竞猜的 adId：先看 id 关键字，再看后台标题 */
    private static String findPvpQuizAdId(JSONArray adIdList, JSONObject displayConfig, String fallbackAdId, boolean gold) {
        if (adIdList != null) {
            for (int i = 0; i < adIdList.length(); i++) {
                String id = adIdList.optString(i, "");
                if (id.isEmpty()) {
                    continue;
                }
                String title = "";
                JSONObject config = displayConfig == null ? null : displayConfig.optJSONObject(id);
                if (config != null) {
                    title = config.optString("title", "");
                }
                String upper = id.toUpperCase(Locale.ROOT);
                if (gold) {
                    if (upper.contains("GOLD") || title.contains("黄金")) {
                        return id;
                    }
                } else if (upper.contains("RECYCLE") || title.contains("回收")) {
                    return id;
                }
            }
        }
        if (!gold && fallbackAdId != null && !fallbackAdId.isEmpty()
                && !fallbackAdId.toUpperCase(Locale.ROOT).contains("GOLD")) {
            return fallbackAdId;
        }
        return "";
    }

    /** 回收竞猜：取题 → AI答/百度搜索选答案 → 提交 → 触发奖品后按业务号回查 */
    private static void runPvpQuiz(JSONObject home, String adSlotId, String adId, String label, String flagKey) {
        if (Status.hasFlagToday(flagKey)) {
            return;
        }
        try {
            JSONObject quizResp = MessageUtil.newJSONObject(AntForestRpcCall.queryPvpQuizContent(adId, adSlotId));
            if (quizResp == null || (!quizResp.has("contentType") && !quizResp.has("content")
                    && !MessageUtil.checkResultCode(TAG, quizResp))) {
                return;
            }
            JSONObject resp = pvpUnwrap(quizResp);
            String contentType = resp.optString("contentType", "");
            Log.i(TAG, "1V1" + label + " contentType=" + contentType + "#adId=" + adId);
            if (!"PVP_RECYCLE_QUIZ".equals(contentType)) {
                Log.i(TAG, "1V1" + label + "题目类型异常：" + contentType);
                return;
            }
            JSONObject content = resp.optJSONObject("content");
            if (content == null) {
                Log.record("森林比赛🆚" + label + "题目缺失");
                return;
            }
            if (content.optBoolean("answered")) {
                Status.flagToday(flagKey);
                Log.other("森林比赛🆚" + label + "今日已答过");
                return;
            }
            String question = content.optString("questionText", "");
            String questionId = content.optString("questionId", "");
            long waterEnergy = content.optLong("waterEnergy", -1L);
            JSONArray answerArr = content.optJSONArray("answers");
            if (question.isEmpty() || questionId.isEmpty() || waterEnergy < 0 || answerArr == null || answerArr.length() == 0) {
                Log.record("森林比赛🆚" + label + "题目不完整");
                return;
            }
            List<JSONObject> options = new ArrayList<>();
            List<String> texts = new ArrayList<>();
            for (int i = 0; i < answerArr.length(); i++) {
                if (ForestRequestGate.isStopped()) {
                    break;
                }
                JSONObject option = answerArr.optJSONObject(i);
                if (option == null || option.optString("answerId", "").isEmpty() || option.optString("text", "").isEmpty()) {
                    continue;
                }
                options.add(option);
                texts.add(option.optString("text"));
            }
            if (options.isEmpty()) {
                Log.record("森林比赛🆚" + label + "选项缺失");
                return;
            }
            long userEnergy = home.optLong("userEnergy", -1L);
            if (userEnergy >= 0 && userEnergy < waterEnergy) {
                Log.record("森林比赛🆚" + label + "需浇水" + waterEnergy + "g，当前" + userEnergy + "g 不足，跳过");
                return;
            }
            JSONObject selected = null;
            JSONObject supplied = content.optJSONObject("correctAnswer");
            String suppliedId = supplied == null ? "" : supplied.optString("answerId", "");
            for (JSONObject option : options) {
                if (ForestRequestGate.isStopped()) {
                    break;
                }
                if (!suppliedId.isEmpty() && suppliedId.equals(option.optString("answerId"))) {
                    selected = option;
                    break;
                }
            }
            if (selected == null) {
                String answer = AnswerAI.getAnswer(question, texts);
                for (JSONObject option : options) {
                    if (ForestRequestGate.isStopped()) {
                        break;
                    }
                    if (!answer.isEmpty() && answer.equals(option.optString("text"))) {
                        selected = option;
                        break;
                    }
                }
            }
            if (selected == null) {
                selected = options.get(0);
            }
            ForestRequestGate.pause(RandomUtil.nextInt(1500, 4000));
            JSONObject submitResp = MessageUtil.newJSONObject(
                    AntForestRpcCall.submitPvpQuizAnswer(adId, questionId, selected.optString("answerId")));
            if (submitResp == null || (!submitResp.has("triggered") && !submitResp.has("correct")
                    && !MessageUtil.checkResultCode(TAG, submitResp))) {
                return;
            }
            JSONObject submitted = pvpUnwrap(submitResp);
            Status.flagToday(flagKey);
            Log.other("森林比赛🆚" + label + (submitted.optBoolean("correct") ? "答对" : "已提交")
                    + "#浇水" + waterEnergy + "g");
            if (!submitted.optBoolean("triggered")) {
                return;
            }
            String outBizNo = submitted.optString("outBizNo", "");
            if (outBizNo.isEmpty()) {
                Log.record("森林比赛🆚" + label + "已触发奖品但无业务号");
                return;
            }
            ForestRequestGate.pause(RandomUtil.nextInt(2000, 5000));
            JSONObject rewardRaw = MessageUtil.newJSONObject(AntForestRpcCall.queryPvpQuizReward(outBizNo));
            if (rewardRaw == null) {
                return;
            }
            String prize = pvpQuizPrize(pvpUnwrap(rewardRaw), outBizNo);
            if (!prize.isEmpty()) {
                Log.other("森林比赛🆚" + label + "奖品[" + prize + "]");
            } else {
                Log.record("森林比赛🆚" + label + "奖品回查无结果#业务号" + outBizNo);
            }
        } catch (Throwable th) {
            Log.err(TAG, "runPvpQuiz(" + label + ") err:", th);
        }
    }

    /**
     * 黄金竞猜：猜当日/次日黄金涨跌，浇能量押看涨(UP)或看跌(DOWN)。
     * pageStatus：GUESSABLE 可押注 / PENDING 已押待公布 / CLAIMABLE 可领奖 / ROUND_ENDED 本轮已截止。
     */
    private static void runPvpGoldQuiz(JSONObject home, String adSlotId, String adId, String flagKey) {
        if (Status.hasFlagToday(flagKey)) {
            return;
        }
        try {
            JSONObject quizResp = MessageUtil.newJSONObject(AntForestRpcCall.queryPvpQuizContent(adId, adSlotId));
            if (quizResp == null || (!quizResp.has("contentType") && !quizResp.has("content")
                    && !MessageUtil.checkResultCode(TAG, quizResp))) {
                return;
            }
            JSONObject resp = pvpUnwrap(quizResp);
            String contentType = resp.optString("contentType", "");
            Log.i(TAG, "1V1黄金竞猜 contentType=" + contentType + "#adId=" + adId);
            if (!contentType.isEmpty() && !"PVP_GOLD_GUESS".equals(contentType)) {
                Log.i(TAG, "1V1黄金竞猜类型异常：" + contentType);
                return;
            }
            JSONObject content = resp.optJSONObject("content");
            if (content == null) {
                Log.record("森林比赛🆚黄金竞猜题目缺失");
                return;
            }
            String status = content.optString("pageStatus", "");
            String predictDirection = content.optString("predictDirection", "");
            long waterEnergy = content.optLong("waterEnergy", 10L);
            if ("GUESSABLE".equals(status)) {
                long userEnergy = home.optLong("userEnergy", -1L);
                if (userEnergy >= 0 && userEnergy < waterEnergy) {
                    Log.record("森林比赛🆚黄金竞猜需浇水" + waterEnergy + "g，当前" + userEnergy + "g 不足，跳过");
                    return;
                }
                String direction = RandomUtil.nextInt(0, 2) == 0 ? "UP" : "DOWN";
                ForestRequestGate.pause(RandomUtil.nextInt(1500, 4000));
                JSONObject submitResp = MessageUtil.newJSONObject(
                        AntForestRpcCall.submitPvpGoldQuizAnswer(adId, adSlotId, direction));
                if (submitResp == null || (!submitResp.has("resData") && !MessageUtil.checkResultCode(TAG, submitResp))) {
                    return;
                }
                JSONObject submitted = pvpUnwrap(submitResp);
                if (!"SUCCESS".equals(submitted.optString("resultCode", ""))
                        && !submitted.optBoolean("success", false)) {
                    Log.record("森林比赛🆚黄金竞猜提交失败#" + submitted.optString("resultDesc", ""));
                    return;
                }
                Status.flagToday(flagKey);
                Log.other("森林比赛🆚黄金竞猜已提交#" + ("UP".equals(direction) ? "看涨" : "看跌")
                        + "#浇水" + waterEnergy + "g");
                String prize = pvpGoldPrize(submitted);
                if (prize.isEmpty() && submitted.optBoolean("triggered")) {
                    String outBizNo = submitted.optString("outBizNo", "");
                    if (!outBizNo.isEmpty()) {
                        ForestRequestGate.pause(RandomUtil.nextInt(2000, 5000));
                        JSONObject rewardRaw = MessageUtil.newJSONObject(AntForestRpcCall.queryPvpQuizReward(outBizNo));
                        if (rewardRaw != null) {
                            prize = pvpQuizPrize(pvpUnwrap(rewardRaw), outBizNo);
                        }
                    }
                }
                if (!prize.isEmpty()) {
                    Log.other("森林比赛🆚黄金竞猜奖品[" + prize + "]");
                }
            } else if ("CLAIMABLE".equals(status)) {
                ForestRequestGate.pause(RandomUtil.nextInt(1500, 4000));
                JSONObject claimResp = MessageUtil.newJSONObject(
                        AntForestRpcCall.claimPvpGoldQuizReward(adId, adSlotId, predictDirection));
                if (claimResp == null) {
                    return;
                }
                JSONObject claimed = pvpUnwrap(claimResp);
                if ("SUCCESS".equals(claimed.optString("resultCode", "")) || claimed.optBoolean("success", false)) {
                    Status.flagToday(flagKey);
                    String prize = pvpGoldPrize(claimed);
                    Log.other("森林比赛🆚黄金竞猜领奖成功" + (prize.isEmpty() ? "" : "[" + prize + "]"));
                } else {
                    Log.record("森林比赛🆚黄金竞猜领奖未成功#" + claimed.optString("resultDesc",
                            claimed.optString("errorMessage", "")));
                }
            } else if ("PENDING".equals(status)) {
                if (!Status.hasFlagToday("forest::pvpGoldPendingLogged")) {
                    Status.flagToday("forest::pvpGoldPendingLogged");
                    String dirText = "UP".equals(predictDirection) ? "看涨"
                            : ("DOWN".equals(predictDirection) ? "看跌" : "待公布");
                    Log.other("森林比赛🆚黄金竞猜已参与#" + dirText + "，等待公布结果");
                }
            } else if ("ROUND_ENDED".equals(status)) {
                if (!Status.hasFlagToday("forest::pvpGoldRoundEnded")) {
                    Status.flagToday("forest::pvpGoldRoundEnded");
                    Log.other("森林比赛🆚黄金竞猜本轮已截止，等待新一轮");
                }
            } else {
                Log.i(TAG, "1V1黄金竞猜状态未处理：" + status);
            }
        } catch (Throwable th) {
            Log.err(TAG, "runPvpGoldQuiz err:", th);
        }
    }

    private static String pvpGoldPrize(JSONObject submitted) {
        if (submitted == null) {
            return "";
        }
        JSONObject prizeInfo = submitted.optJSONObject("prizeInfo");
        if (prizeInfo == null) {
            return "";
        }
        JSONObject showCfg = prizeInfo.optJSONObject("rightsShowDataConfig");
        JSONObject showData = showCfg == null ? null : showCfg.optJSONObject("rightsShowData");
        String name = showData == null ? "" : showData.optString("name", "");
        int num = showData == null ? 0 : showData.optInt("num", 0);
        if (name.isEmpty()) {
            name = prizeInfo.optString("prizeDesc", "").trim();
        }
        return num > 1 ? name + "×" + num : name;
    }

    private static JSONObject pvpUnwrap(JSONObject jo) {
        if (jo == null) {
            return null;
        }
        JSONObject data = jo.optJSONObject("resData");
        return data == null ? jo : data;
    }

    private static String pvpQuizPrize(JSONObject rewardResp, String outBizNo) {
        if (rewardResp == null) {
            return "";
        }
        JSONObject result = rewardResp.optJSONObject("combineHandlerVOMap");
        result = result == null ? null : result.optJSONObject("queryWelfareLotteryResult");
        JSONArray draws = result == null ? null : result.optJSONArray("drawInfoList");
        if (draws == null) {
            return "";
        }
        for (int i = 0; i < draws.length(); i++) {
            if (ForestRequestGate.isStopped()) {
                break;
            }
            JSONObject draw = draws.optJSONObject(i);
            if (draw == null || !outBizNo.equals(draw.optString("bizId", ""))) {
                continue;
            }
            String name = draw.optString("prizeName", draw.optString("prizeId", ""));
            int num = draw.optInt("prizeNum", 0);
            JSONObject extInfo = draw.optJSONObject("extInfo");
            String extEnergy = extInfo == null ? "" : extInfo.optString("energyNum", "");
            return name + (num > 0 ? "×" + num : "") + (extEnergy.isEmpty() ? "" : "(" + extEnergy + ")");
        }
        return "";
    }
}
