package io.github.daqinshihuang.sesame.model.task.antFarm;

import org.json.JSONArray;
import org.json.JSONObject;

import io.github.daqinshihuang.sesame.model.base.TaskCommon;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.MessageUtil;
import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;

/**
 * 庄园「投喂小鸡」轻量检查（独立于庄园每日一次的整轮任务）。
 *
 * <p>由「打开支付宝」触发，每次满足触发间隔都会执行（一天可多次）：
 * 先查询庄园状态，检测两件事——「有没有饲料」与「小鸡是否需要喂食」，
 * 两样都满足才投喂一次。只做「查询状态 + 喂食」，不跑庄园整轮任务
 * （不领任务奖励、不抽抽乐、不收鸡屎、不处理好友等）。
 *
 * <p>需要喂食的判定：
 * <ul>
 *   <li>小鸡在自家庄园（HOME）且处于 {@code HUNGRY}（槽空挨饿）；或</li>
 *   <li>小鸡处于 {@code EATING} 但槽内剩余饲料已基本吃完（≤ {@link #TROUGH_LOW_THRESHOLD}g）。</li>
 * </ul>
 * 不喂的情况：小鸡不在家（在好友家/外出/探险/工作）、在睡觉（{@code SLEEPY}）、
 * 槽内还有饲料（不需要喂）、库存饲料不足一次投喂量（{@code < 180g}）、服务端返回槽已满。
 */
public final class FarmFeedCheck {

    /** 沿用庄园模块 TAG：风控冷却/限制按模块名识别，保证与整轮庄园共用同一套风控状态。 */
    private static final String TAG = "AntFarm";
    /** 一次投喂消耗的饲料量（g）。 */
    private static final int FEED_COST = 180;
    /** 槽内剩余饲料不高于该值才视为「需要补喂」：槽未空时投喂会被服务端拒绝（饲料槽已满）。 */
    private static final int TROUGH_LOW_THRESHOLD = 10;
    /** 服务端「饲料槽已满」结果码（与 AntFarm.CODE_FEED_TROUGH_FULL 一致）。 */
    private static final String CODE_FEED_TROUGH_FULL = "331";

    private FarmFeedCheck() {
    }

    /**
     * 检查庄园并视需要投喂小鸡。
     *
     * @param trigger 触发来源（仅用于日志展示，如「打开支付宝」）
     * @return true 表示本次确实投喂成功
     */
    public static boolean checkAndFeed(String trigger) {
        try {
            String uid = UserIdMap.getCurrentUid();
            if (uid == null || uid.isEmpty()) {
                return false;
            }
            // 庄园模块处于风控冷却/限制时不做任何请求
            if (TaskCommon.skipModuleIfUnavailable(TAG, "庄园喂鸡检查")) {
                return false;
            }
            // 重置庄园请求闸门（节拍/同 key 计数/熔断）：独立检查不与整轮共用上一轮状态
            FarmRequestGate.beginRound();

            JSONObject jo = new JSONObject(AntFarmRpcCall.enterFarm("", uid));
            if (!MessageUtil.checkMemo(TAG, jo)) {
                return false;
            }
            JSONObject farmVO = jo.optJSONObject("farmVO");
            if (farmVO == null) {
                Log.i(TAG, "喂鸡检查：进园响应缺少 farmVO，跳过");
                return false;
            }
            int foodStock = farmVO.optInt("foodStock", 0);
            int foodStockLimit = farmVO.optInt("foodStockLimit", 0);
            JSONObject subFarmVO = farmVO.optJSONObject("subFarmVO");
            if (subFarmVO == null) {
                Log.i(TAG, "喂鸡检查：进园响应缺少 subFarmVO，跳过");
                return false;
            }
            String farmId = subFarmVO.optString("farmId", "");
            int foodInTrough = subFarmVO.optInt("foodInTrough", 0);

            // 找自家小鸡（masterFarmId == 自家农场 id）
            JSONObject myAnimal = null;
            JSONArray animals = subFarmVO.optJSONArray("animals");
            if (animals != null) {
                for (int i = 0; i < animals.length(); i++) {
                    JSONObject a = animals.optJSONObject(i);
                    if (a != null && farmId.equals(a.optString("masterFarmId", ""))) {
                        myAnimal = a;
                        break;
                    }
                }
            }
            if (myAnimal == null) {
                Log.i(TAG, "喂鸡检查：未找到自家小鸡，跳过");
                return false;
            }
            JSONObject status = myAnimal.optJSONObject("animalStatusVO");
            String feedStatus = status != null ? status.optString("animalFeedStatus", "") : "";
            String interactStatus = status != null ? status.optString("animalInteractStatus", "") : "";
            // 槽内剩余 = 本次投喂量 - 已吃量（与 autoFeedAnimal 的算法一致）
            double eaten = myAnimal.optDouble("foodHaveEatten", 0d);
            double troughLeft = Math.max(0d, foodInTrough - eaten);
            String stateText = "状态=" + feedStatus + "/" + interactStatus
                    + "，槽内约" + (int) troughLeft + "g，库存" + foodStock + "/" + foodStockLimit + "g";

            // 1) 是不是需要喂食：不在家 / 睡觉 / 槽里还有饲料 → 不喂
            if (!"HOME".equals(interactStatus)) {
                Log.record("庄园喂鸡检查🥣" + trigger + "#小鸡不在家[" + stateText + "]，本次不喂");
                return false;
            }
            if ("SLEEPY".equals(feedStatus)) {
                Log.record("庄园喂鸡检查🥣" + trigger + "#小鸡在睡觉[" + stateText + "]，不需要喂");
                return false;
            }
            boolean hungry = "HUNGRY".equals(feedStatus);
            boolean troughEmpty = troughLeft <= TROUGH_LOW_THRESHOLD;
            boolean needFeed = hungry || ("EATING".equals(feedStatus) && troughEmpty);
            if (!needFeed) {
                Log.record("庄园喂鸡检查🥣" + trigger + "#小鸡不需要喂食[" + stateText + "]");
                return false;
            }

            // 2) 有没有饲料：库存至少够一次投喂（180g）
            if (foodStock < FEED_COST) {
                Log.record("庄园喂鸡检查🥣" + trigger + "#需要喂食但饲料不足[库存" + foodStock
                        + "g<" + FEED_COST + "g]，本次不喂[" + stateText + "]");
                return false;
            }

            // 3) 投喂
            JSONObject r = new JSONObject(AntFarmRpcCall.feedAnimal(farmId));
            boolean ok = MessageUtil.checkMemo(TAG, r);
            if (!ok && CODE_FEED_TROUGH_FULL.equals(r.optString("resultCode"))) {
                Log.record("庄园喂鸡检查🥣" + trigger + "#饲料槽已满，本次不喂[" + stateText + "]");
                return false;
            }
            if (!ok) {
                String memo = r.optString("memo", r.optString("resultDesc", "未返回原因"));
                Log.record("庄园喂鸡检查🥣" + trigger + "#投喂失败：" + memo + "[" + stateText + "]");
                return false;
            }
            int after = r.optInt("foodStock", Math.max(0, foodStock - FEED_COST));
            int cost = Math.max(0, foodStock - after);
            Log.record("庄园喂鸡检查🥣" + trigger + "#检测到小鸡需要喂食[" + stateText
                    + "]#投喂成功#消耗[" + cost + "g]#剩余[" + after + "g饲料]");
            return true;
        } catch (Throwable t) {
            Log.err(TAG, "喂鸡检查 err:", t);
            return false;
        }
    }
}
