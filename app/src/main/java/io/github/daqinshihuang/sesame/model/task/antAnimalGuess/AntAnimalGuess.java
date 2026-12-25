/*
 * ===== Sesame-F 能力融合 =====
 * 本文件移植自上游：Xu (Sure-Xu)
 * 原包名：见对应上游仓库（已隔离）
 * 现包名：io.github.daqinshihuang.sesame
 * 说明：保留上游版权与原有能力，仅统一包名、导入与兼容接口。
 */
package io.github.daqinshihuang.sesame.model.task.antAnimalGuess;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.HashSet;
import java.util.Set;

import io.github.daqinshihuang.sesame.data.ModelFields;
import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.modelFieldExt.BooleanModelField;
import io.github.daqinshihuang.sesame.data.modelFieldExt.ChoiceModelField;
import io.github.daqinshihuang.sesame.data.modelFieldExt.IntegerModelField;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.hook.AnimalSportsRpc;
import io.github.daqinshihuang.sesame.hook.AuthCodeHelper;
import io.github.daqinshihuang.sesame.util.Log;
import io.github.daqinshihuang.sesame.util.Status;
import io.github.daqinshihuang.sesame.util.TimeUtil;

/**
 * 动物竞猜（支付宝「动物运动会」，彩票频道 zoo-game-alipay）。
 *
 * <p>历史上这个模块连的是一台第三方私服（dongwuyouxi.com），那台服务器早已下线，
 * 从手机和电脑两侧都连不上，所以无论怎么换 token 都不会成功。现在改成直接调支付宝自己的 mtop：
 * 取活动配置 → 换授权码 → 查积分与当前期号 → 领任务奖励，可选按上限自动下注。
 *
 * <p>下注是花积分赌冠军，默认关闭；开启后每期只下一次，注数由「单期最多注数」决定（0 表示不下注）。
 */
public class AntAnimalGuess extends ModelTask {

    private static final String TAG = "AntAnimalGuess";
    private static final String DISPLAY_NAME = "动物竞猜";

    /** 选项字母顺序与页面一致：A=饿小宝 … F=欢猩 */
    private static final String[] ITEMS = {"A", "B", "C", "D", "E", "F"};
    private static final String[] ITEM_NAMES = {"饿小宝", "盒马", "虾仔", "支小宝", "票票", "欢猩"};

    /** 本次进程内已经下过注的期号，避免同一期重复请求 */
    private static final Set<String> BET_ISSUES = new HashSet<>();

    /** 押注对象策略：下标与 getFields 里的选项数组一一对应 */
    private static final String[] PICK_NAMES = {"榜首", "固定饿小宝", "随机", "押冷门"};

    private BooleanModelField animalGuess;
    private BooleanModelField animalGuessBet;
    private IntegerModelField animalGuessBetLimit;
    private ChoiceModelField animalGuessPick;
    private final java.util.Random random = new java.util.Random();

    @Override
    public String getName() {
        return DISPLAY_NAME;
    }

    @Override
    public ModelGroup getGroup() {
        return ModelGroup.OTHER;
    }

    @Override
    public ModelFields getFields() {
        ModelFields modelFields = new ModelFields();
        modelFields.addField(animalGuess = new BooleanModelField("animalGuess", "动物竞猜 | 自动签到", false));
        modelFields.addField(animalGuessBet = new BooleanModelField("animalGuessBet", "动物竞猜 | 自动下注", false));
        modelFields.addField(animalGuessBetLimit = new IntegerModelField(
                "animalGuessBetLimit", "动物竞猜 | 单期最多注数(0-100)", 1, 0, 100));
        modelFields.addField(animalGuessPick = new ChoiceModelField(
                "animalGuessPick", "动物竞猜 | 押注对象", 0, PICK_NAMES));
        return modelFields;
    }

    @Override
    public Boolean check() {
        return true;
    }

    @Override
    public void run() {
        try {
            if (!animalGuess.getValue()) {
                return;
            }
            AnimalGuessRequestGate.beginRound();
            String accessCode = loadAccessCode();
            if (accessCode == null || accessCode.isEmpty()) {
                return;
            }
            String authCode = AuthCodeHelper.getAuthCode(AnimalSportsRpc.APP_ID);
            String authNote = authCode == null || authCode.isEmpty()
                    ? "授权码获取失败"
                    : "授权码 " + authCode.substring(0, Math.min(8, authCode.length())) + "***";
            Log.record(DISPLAY_NAME + "：" + authNote);

            int point = showAccount(accessCode, authCode);
            receiveTasks();
            if (point >= 0) {
                maybeBet(accessCode, authCode, point);
            }
        } catch (Throwable t) {
            Log.err(TAG, DISPLAY_NAME + " start.run err:", t);
        }
    }

    /** 活动配置里的 accessCode，后续所有接口都要带 */
    private String loadAccessCode() {
        JSONObject cfg = AnimalSportsRpc.config();
        if (!AnimalSportsRpc.isOk(cfg)) {
            Log.other(DISPLAY_NAME + "：取活动配置失败（" + AnimalSportsRpc.retText(cfg)
                    + "），本轮跳过");
            return null;
        }
        JSONObject data = AnimalSportsRpc.data(cfg);
        String accessCode = data == null ? "" : data.optString("accessCode", "");
        if (accessCode.isEmpty()) {
            Log.other(DISPLAY_NAME + "：活动配置里没有 accessCode，本轮跳过");
            return null;
        }
        return accessCode;
    }

    /** 积分余额 + 当前期号，返回积分（取不到返回 -1） */
    private int showAccount(String accessCode, String authCode) {
        int point = -1;
        JSONObject amount = AnimalSportsRpc.userAmount(accessCode, authCode);
        if (AnimalSportsRpc.isOk(amount)) {
            JSONObject data = AnimalSportsRpc.data(amount);
            if (data != null) {
                point = data.optInt("result", -1);
            }
        } else {
            Log.other(DISPLAY_NAME + "：查积分失败（" + AnimalSportsRpc.retText(amount) + "）");
        }

        JSONObject info = AnimalSportsRpc.info(accessCode, authCode);
        if (AnimalSportsRpc.isOk(info)) {
            JSONObject data = AnimalSportsRpc.data(info);
            if (data != null) {
                String issue = data.optString("issue", "");
                long orderEnd = data.optLong("orderEndTime", 0L);
                String endText = orderEnd > 0
                        ? new java.text.SimpleDateFormat("HH:mm", java.util.Locale.CHINA)
                        .format(new java.util.Date(orderEnd))
                        : "";
                StringBuilder sb = new StringBuilder(DISPLAY_NAME + "：");
                if (point >= 0) {
                    sb.append("积分 ").append(point);
                }
                if (!issue.isEmpty()) {
                    sb.append(point >= 0 ? "，" : "").append("第 ").append(issue).append(" 期");
                    if (!endText.isEmpty()) {
                        sb.append("（").append(endText).append(" 截止）");
                    }
                }
                Log.other(sb.toString());
                infoCache = data;
                return point;
            }
        } else {
            Log.other(DISPLAY_NAME + "：查期号失败（" + AnimalSportsRpc.retText(info) + "）");
        }
        if (point >= 0) {
            Log.other(DISPLAY_NAME + "：积分 " + point);
        }
        infoCache = null;
        return point;
    }

    /** 最近一次 getInfo 的 data，供下注取期号/赔率/单价 */
    private JSONObject infoCache;

    /** 可选：按上限下注当期冠军 */
    private void maybeBet(String accessCode, String authCode, int point) {
        if (!animalGuessBet.getValue()) {
            return;
        }
        Integer limitValue = animalGuessBetLimit.getValue();
        int limit = limitValue == null ? 0 : limitValue;
        if (limit <= 0) {
            Log.other(DISPLAY_NAME + "：单期注数上限为 0，不下注");
            return;
        }
        JSONObject data = infoCache;
        if (data == null) {
            Log.other(DISPLAY_NAME + "：没有期号信息，跳过下注");
            return;
        }
        if (data.optInt("issueStatus", 0) == 3) {
            Log.other(DISPLAY_NAME + "：本期已停售，跳过下注");
            return;
        }
        // 每期只有几分钟，卡在截止点上下单会被服务端拒（ISSUE_CANT_BET），
        // 留 3 秒余量提前放弃，避免刷出无意义的失败日志。
        long orderEnd = data.optLong("orderEndTime", 0L);
        if (orderEnd > 0 && System.currentTimeMillis() >= orderEnd - 3000) {
            Log.other(DISPLAY_NAME + "：本期已到截止时间，等下期再下注");
            return;
        }
        long issueId = data.optLong("issueId", 0L);
        String issue = data.optString("issue", String.valueOf(issueId));
        if (issueId <= 0L) {
            Log.other(DISPLAY_NAME + "：没有有效期号，跳过下注");
            return;
        }
        synchronized (BET_ISSUES) {
            if (BET_ISSUES.contains(issue)) {
                Log.other(DISPLAY_NAME + "：第 " + issue + " 期已下注，跳过");
                return;
            }
        }

        int chip = 20;
        JSONArray chipArray = data.optJSONArray("betNumber");
        if (chipArray != null && chipArray.length() > 0) {
            int v = chipArray.optInt(0, 0);
            if (v > 0) {
                chip = v;
            }
        }
        int cost = chip * limit;
        if (point < cost) {
            Log.other(DISPLAY_NAME + "：积分不足（下注需要 " + cost + "，当前 " + point + "），跳过");
            return;
        }

        int pick = pickItem(data);
        String betNumber = limit + ":" + ITEMS[pick] + ":" + chip;
        JSONObject order = AnimalSportsRpc.createOrder(issueId, betNumber, accessCode, authCode);
        if (AnimalSportsRpc.isOk(order)) {
            synchronized (BET_ISSUES) {
                BET_ISSUES.add(issue);
            }
            JSONObject d = AnimalSportsRpc.data(order);
            String left = d == null ? "" : "，剩余积分 " + d.optInt("amount", point - cost);
            Log.other(DISPLAY_NAME + "：第 " + issue + " 期下注 " + ITEMS[pick] + "（"
                    + ITEM_NAMES[pick] + "）" + limit + " 注（" + pickName() + "），消耗 "
                    + cost + " 积分" + left);
            return;
        }
        String ret = AnimalSportsRpc.retText(order);
        if (ret.contains("UPFEENUM_OF_ISSUE")) {
            Log.other(DISPLAY_NAME + "：第 " + issue + " 期已经猜过，等下期");
            synchronized (BET_ISSUES) {
                BET_ISSUES.add(issue);
            }
        } else if (ret.contains("RISK_AMOUNT_NOT_ENOUGH")) {
            Log.other(DISPLAY_NAME + "：当日参与额度已达上限");
        } else if (ret.contains("YUENOTENOUGH")) {
            Log.other(DISPLAY_NAME + "：积分不足，下注失败");
        } else {
            Log.other(DISPLAY_NAME + "：下注失败（" + ret + "）");
        }
    }

    /**
     * 按「押注对象」设置决定押谁。
     *
     * <p>leaderboard 是近 100 期的冠军次数统计，形如 {@code ["A_21", "C_17", …]}，按次数从多到少排列。
     * <ul>
     *   <li>榜首：取统计第一名的动物；</li>
     *   <li>固定饿小宝：无条件押 A；</li>
     *   <li>随机：六个动物里随机一个（不看统计）；</li>
     *   <li>押冷门：取统计末尾，也就是近 100 期夺冠最少的那个。</li>
     * </ul>
     * 没有统计数据时，除「随机」外都退回 A（饿小宝）。
     */
    private int pickItem(JSONObject data) {
        int mode = pickMode();
        JSONArray board = data.optJSONArray("leaderboard");
        if (mode == 2) {
            return random.nextInt(ITEMS.length);
        }
        if (mode == 1) {
            return 0;
        }
        int fallback = 0;
        if (board != null && board.length() > 0) {
            String raw = board.optString(mode == 3 ? board.length() - 1 : 0, "");
            int idx = raw.indexOf('_');
            String letter = idx > 0 ? raw.substring(0, idx) : raw;
            for (int i = 0; i < ITEMS.length; i++) {
                if (ITEMS[i].equalsIgnoreCase(letter)) {
                    return i;
                }
            }
        }
        return fallback;
    }

    /** 当前策略下标，越界回退到 0（榜首） */
    private int pickMode() {
        Integer v = animalGuessPick == null ? null : animalGuessPick.getValue();
        int mode = v == null ? 0 : v;
        return mode < 0 || mode >= PICK_NAMES.length ? 0 : mode;
    }

    private String pickName() {
        return PICK_NAMES[pickMode()];
    }

    /** 把已完成待领取的任务奖励领掉 */
    private void receiveTasks() {
        JSONObject res = AnimalSportsRpc.taskList();
        if (!AnimalSportsRpc.isOk(res)) {
            Log.other(DISPLAY_NAME + "：取任务列表失败（" + AnimalSportsRpc.retText(res) + "）");
            return;
        }
        JSONObject data = AnimalSportsRpc.data(res);
        JSONArray list = data == null ? null : data.optJSONArray("userGroupTaskList");
        if (list == null || list.length() == 0) {
            Log.other(DISPLAY_NAME + "：没有任务");
            return;
        }
        int claimed = 0;
        for (int i = 0; i < list.length(); i++) {
            JSONObject task = list.optJSONObject(i);
            if (task == null) {
                continue;
            }
            if (task.optInt("status", 0) != 1 || task.optInt("rewardStatus", 0) == 1) {
                continue;
            }
            String name = task.optString("name", "任务");
            String userTaskId = task.optString("userTaskId", task.optString("taskId", ""));
            if (userTaskId.isEmpty()) {
                continue;
            }
            JSONObject reward = AnimalSportsRpc.reward(userTaskId, task.optString("source", "1"));
            if (AnimalSportsRpc.isOk(reward)) {
                claimed++;
                Log.other(DISPLAY_NAME + "：领取「" + name + "」成功");
            } else {
                Log.other(DISPLAY_NAME + "：领取「" + name + "」失败（" + AnimalSportsRpc.retText(reward) + "）");
            }
            AnimalGuessRequestGate.pause(400);
            if (AnimalGuessRequestGate.isStopped()) {
                Log.other(DISPLAY_NAME + "：已熔断（" + AnimalGuessRequestGate.stopDetail() + "），结束本轮领奖");
                break;
            }
        }
        if (claimed == 0) {
            Log.record(DISPLAY_NAME + "：暂无可领取的任务奖励");
        }
    }
}
