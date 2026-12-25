package io.github.daqinshihuang.sesame.model.task.antForest;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import io.github.daqinshihuang.sesame.model.normal.answerAI.AnswerAI;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.RandomUtil;
import io.github.daqinshihuang.sesame.util.Statistics;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 1V1 能量挑战：自动开启、查询对局、领取奖励。
 * <p>只依赖 RPC 与统计，不引用配置字段与收取运行态。
 */
public final class AntForestPvp {

    private static final String TAG = AntForestV2.class.getSimpleName();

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

    /** 查询 1V1 主页信息，有奖励顺手领取。 */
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
     * 1V1 能量补给站·每日竞猜：pvp 首页取广告位 → 取题 → AI答/百度搜索选答案 →
     * 提交 answerId → 触发奖品后按业务号回查结果。
     */
    public static void pvpQuiz() {
        if (Status.hasFlagToday("forest::pvpQuiz")) {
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
            String adId = slot.optString("defaultAdId", "");
            if (adId.isEmpty()) {
                JSONArray idList = slot.optJSONArray("adIdList");
                if (idList != null && idList.length() > 0) {
                    adId = idList.optString(0, "");
                }
            }
            if (adSlotId.isEmpty() || adId.isEmpty()) {
                Log.record("森林比赛🆚竞猜入口不完整#adSlotId=" + adSlotId + "#adId=" + adId);
                return;
            }
            JSONObject quizResp = MessageUtil.newJSONObject(AntForestRpcCall.queryPvpQuizContent(adId, adSlotId));
            if (quizResp == null || (!quizResp.has("contentType") && !quizResp.has("content")
                    && !MessageUtil.checkResultCode(TAG, quizResp))) {
                return;
            }
            JSONObject resp = pvpUnwrap(quizResp);
            if (!"PVP_RECYCLE_QUIZ".equals(resp.optString("contentType", ""))) {
                Log.i(TAG, "1V1竞猜题目类型异常：" + resp.optString("contentType"));
                return;
            }
            JSONObject content = resp.optJSONObject("content");
            if (content == null) {
                Log.record("森林比赛🆚竞猜题目缺失");
                return;
            }
            if (content.optBoolean("answered")) {
                Status.flagToday("forest::pvpQuiz");
                Log.other("森林比赛🆚今日竞猜已答过");
                return;
            }
            String question = content.optString("questionText", "");
            String questionId = content.optString("questionId", "");
            long waterEnergy = content.optLong("waterEnergy", -1L);
            JSONArray answerArr = content.optJSONArray("answers");
            if (question.isEmpty() || questionId.isEmpty() || waterEnergy < 0 || answerArr == null || answerArr.length() == 0) {
                Log.record("森林比赛🆚竞猜题目不完整");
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
                Log.record("森林比赛🆚竞猜选项缺失");
                return;
            }
            long userEnergy = home.optLong("userEnergy", -1L);
            if (userEnergy >= 0 && userEnergy < waterEnergy) {
                Log.record("森林比赛🆚竞猜需浇水" + waterEnergy + "g，当前" + userEnergy + "g 不足，跳过");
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
            Status.flagToday("forest::pvpQuiz");
            Log.other("森林比赛🆚竞猜" + (submitted.optBoolean("correct") ? "答对" : "已提交")
                    + "#浇水" + waterEnergy + "g");
            if (!submitted.optBoolean("triggered")) {
                return;
            }
            String outBizNo = submitted.optString("outBizNo", "");
            if (outBizNo.isEmpty()) {
                Log.record("森林比赛🆚竞猜已触发奖品但无业务号");
                return;
            }
            ForestRequestGate.pause(RandomUtil.nextInt(2000, 5000));
            JSONObject rewardRaw = MessageUtil.newJSONObject(AntForestRpcCall.queryPvpQuizReward(outBizNo));
            if (rewardRaw == null) {
                return;
            }
            String prize = pvpQuizPrize(pvpUnwrap(rewardRaw), outBizNo);
            if (!prize.isEmpty()) {
                Log.other("森林比赛🆚竞猜奖品[" + prize + "]");
            } else {
                Log.record("森林比赛🆚竞猜奖品回查无结果#业务号" + outBizNo);
            }
        } catch (Throwable th) {
            Log.err(TAG, "pvpQuiz err:", th);
        }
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
