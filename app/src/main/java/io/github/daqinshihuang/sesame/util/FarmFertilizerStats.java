package io.github.daqinshihuang.sesame.util;

import io.github.daqinshihuang.sesame.util.idMap.UserIdMap;
import io.github.daqinshihuang.sesame.ui.settings.WriteResultPolicy;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 农场肥料收益汇总：按账号累计「当天 0 点之后」获得的肥料（克），每次农场模块结束时输出一行当日累计。
 * <p>为什么单独记：肥料来源很散（签到、礼包、任务、砸蛋、刮刮乐、庄园小鸡、新村…），
 * 各自散落在分类日志里；跑完想知道「这个账号今天一共拿到多少肥料」，
 * 只能翻十几行日志心算，故集中累计、定时汇总。
 * <p>只统计收益，不统计施肥消耗（消耗是支出，与「获取」无关）。
 * <p>按账号简称分桶：多账号轮转时各自算各自的。
 * <p>累计口径是自然日而非单轮：一天内多轮执行时桶不清零，每轮输出的是「截至此刻的今日累计」，
 * 跨过 0 点后整体清零重新累计。
 * <p>累计同时落盘：支付宝进程被强制停止或被杀后，当天累计从磁盘恢复接着算，
 * 否则重启后的「今日总计」会缺掉重启前的那部分。
 */
public final class FarmFertilizerStats {

    private static final String TAG = FarmFertilizerStats.class.getSimpleName();

    /** 落盘文件名：当天各账号的肥料累计 */
    private static final String STATS_FILE_NAME = "fertilizer_stats.json";

    /** 账号简称 → [累计克数, 获得次数]（当天 0 点起） */
    private static final Map<String, int[]> DAY_GAINS = new LinkedHashMap<>();

    /** 每个账号当日施肥次数的权威值（服务端 wateringLeftTimes 换算），覆盖本地逐次累加 */
    private static final Map<String, Integer> SPREAD_USED = new ConcurrentHashMap<>();
    /** 每个账号当日记账起始时的肥料余额（服务端 happyPoint） */
    private static final Map<String, Integer> DAY_START_HAPPY = new ConcurrentHashMap<>();
    /** 每个账号施肥统计所属日期，跨天时重置上述两个基准 */
    private static final Map<String, String> SPREAD_STAT_DATE = new ConcurrentHashMap<>();

    /** DAY_GAINS 所属日期（yyyy-MM-dd）；与今天不一致说明已跨天，桶要整体清零 */
    private static String dayKey;

    /** 是否已从磁盘载入过：只在首次读写时加载一次 */
    private static boolean loaded;

    private FarmFertilizerStats() {
    }

    private static File statsFile() {
        return new File(FileUtil.MAIN_DIRECTORY_FILE, STATS_FILE_NAME);
    }

    private static String today() {
        return Log.DATE_FORMAT_THREAD_LOCAL.get().format(new Date());
    }

    /**
     * 首次读写前把当天已落盘的累计读回内存。
     * <p>只接受当天的存档：昨天及更早的累计已过期，直接丢弃（等同新的一天从头计）。
     * <p>解析失败只留痕、不清空内存：宁可少算也不要让坏文件把已有累计冲掉。
     */
    private static void ensureLoaded() {
        if (loaded) {
            return;
        }
        loaded = true;
        try {
            String json = FileUtil.readFromFile(statsFile());
            if (json.isEmpty()) {
                return;
            }
            JSONObject root = new JSONObject(json);
            String savedDay = root.optString("day", "");
            if (!today().equals(savedDay)) {
                return;
            }
            JSONObject gains = root.optJSONObject("gains");
            if (gains == null) {
                return;
            }
            for (Iterator<String> it = gains.keys(); it.hasNext(); ) {
                String label = it.next();
                JSONArray pair = gains.optJSONArray(label);
                if (pair == null || pair.length() < 2) {
                    continue;
                }
                DAY_GAINS.put(label, new int[]{pair.optInt(0), pair.optInt(1)});
            }
            dayKey = savedDay;
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /** 把当天累计写回磁盘；文件很小（每账号两个整数），每记一笔就写，保证被杀也不丢 */
    private static void save() {
        try {
            JSONObject gains = new JSONObject();
            for (Map.Entry<String, int[]> entry : DAY_GAINS.entrySet()) {
                int[] gain = entry.getValue();
                gains.put(entry.getKey(), new JSONArray().put(gain[0]).put(gain[1]));
            }
            JSONObject root = new JSONObject();
            root.put("day", dayKey);
            root.put("gains", gains);
            if (!WriteResultPolicy.isSaved(FileUtil.write2File(root.toString(), statsFile()))) {
                Log.err(TAG, WriteResultPolicy.failedText("农场化肥统计"));
            }
        } catch (Throwable t) {
            Log.printStackTrace(TAG, t);
        }
    }

    /**
     * 跨天检查：日期变了就清空全部账号的桶，从新一天的 0 点重新累计。
     * <p>放在每次读写前调用，进程跨零点后无需重启也能自动翻篇。
     */
    private static void rollOverIfNewDay() {
        String today = today();
        if (!today.equals(dayKey)) {
            DAY_GAINS.clear();
            dayKey = today;
        }
    }

    /**
     * 收益归属的账号标签。
     * <p>必须用全局当前账号而不是 {@code Log.currentAccountLabel()}：那是线程级标签，
     * 收益记在任务线程、汇总在农场模块线程，两个线程的标签不一致时桶会记错账号、
     * 汇总 remove 不到——表现为只有碰巧标签对上的账号有汇总，其余账号收益凭空消失。
     * 任务串行执行、汇总也在同账号的模块里发生，全局当前账号两边取值一致。
     */
    private static String accountLabel() {
        String label = UserIdMap.getCurrentMaskName();
        return StringUtil.isEmpty(label) ? "当前账号" : label;
    }

    /**
     * 直接读取当天累计，供模块界面的主题主页做跨进程回退。
     * <p>按日历史是 3.7.0 新增文件，升级前或历史尚未补记时，这里仍能取到原有累计；
     * 每次读盘，不复用本进程缓存，避免宿主后写的数据在界面侧一直不可见。
     */
    public static int readTodayGain(String userId) {
        try {
            JSONObject root = new JSONObject(FileUtil.readFromFile(statsFile()));
            if (!today().equals(root.optString("day", ""))) {
                return 0;
            }
            JSONObject gains = root.optJSONObject("gains");
            String label = UserIdMap.getMaskName(userId);
            JSONArray pair = gains == null || StringUtil.isEmpty(label) ? null : gains.optJSONArray(label);
            return pair == null ? 0 : Math.max(0, pair.optInt(0));
        } catch (Throwable t) {
            Log.debug(TAG + " readTodayGain failed: " + t);
            return 0;
        }
    }

    /** 记一笔肥料收益（克）；非正数忽略 */
    public static synchronized void add(int grams) {
        if (grams <= 0) {
            return;
        }
        ensureLoaded();
        rollOverIfNewDay();
        String label = accountLabel();
        int[] gain = DAY_GAINS.get(label);
        if (gain == null) {
            gain = new int[2];
            DAY_GAINS.put(label, gain);
        }
        gain[0] += grams;
        gain[1]++;
        save();
        // 同步归档到按日历史，首页趋势图的“获取肥料”折线读取这里
        DailyStatsHistory.recordFertilizer(UserIdMap.getCurrentUid(), today(), gain[0]);
    }

    /**
     * 用服务端权威数据校准「当日获取肥料」与「当日施肥次数」。
     * <p>数据来自 orchardSyncIndex 的 farmMainAccountInfo：
     * 施肥次数 = 200 - wateringLeftTimes；当日获取 = 当前余额 happyPoint
     * + 今日施肥消耗（次数×单次消耗 wateringCost）- 当日记账起始余额。
     * <p>本地逐次累加会因漏记一条而永久偏小（森林模块同思路用服务端明细覆盖），
     * 这里每轮用服务端值直接覆盖。跨天时以当时余额为基准重新记账。
     */
    public static synchronized void syncSpreadFromServer(int happyPoint, int wateringCost, int usedTimes) {
        if (happyPoint < 0 || usedTimes < 0) {
            return;
        }
        String uid = accountLabel();
        String date = today();
        String prevDate = SPREAD_STAT_DATE.get(uid);
        if (!date.equals(prevDate)) {
            SPREAD_STAT_DATE.put(uid, date);
            DAY_START_HAPPY.put(uid, happyPoint);
            SPREAD_USED.put(uid, usedTimes);
            ensureLoaded();
            rollOverIfNewDay();
            return;
        }
        ensureLoaded();
        rollOverIfNewDay();
        int startHappy = DAY_START_HAPPY.containsKey(uid) ? DAY_START_HAPPY.get(uid) : happyPoint;
        int gained = happyPoint + usedTimes * wateringCost - startHappy;
        if (gained < 0) {
            gained = 0;
        }
        int[] gain = DAY_GAINS.get(uid);
        int prevGained = gain == null ? -1 : gain[0];
        if (gain == null) {
            gain = new int[2];
            DAY_GAINS.put(uid, gain);
        }
        gain[0] = gained;
        int prevSpread = SPREAD_USED.containsKey(uid) ? SPREAD_USED.get(uid) : -1;
        SPREAD_USED.put(uid, usedTimes);
        if (prevSpread != usedTimes || prevGained != gained) {
            Log.record("农场肥料📊服务端校准[今日获取:" + gained + "g(本地" + prevGained + "g) | 今日施肥:" + usedTimes + "次(本地" + prevSpread + "次)]");
        }
        save();
        DailyStatsHistory.recordFertilizer(UserIdMap.getCurrentUid(), date, gain[0]);
    }

    /**
     * 从奖品结构里取肥料克数并记一笔：奖品名含「肥」且带 {@code decideAwardCount} 时才记。
     * <p>抽奖类奖品结构不统一（有的只有 prizeNum），取不到就跳过，不猜。
     */
    public static void addFromPrize(JSONObject prizeVO) {
        try {
            if (prizeVO == null) {
                return;
            }
            String prizeName = prizeVO.optString("prizeName", "");
            if (!prizeName.contains("肥")) {
                return;
            }
            String decided = prizeVO.optString("decideAwardCount", "");
            if (decided.isEmpty()) {
                return;
            }
            add(Integer.parseInt(decided.trim()));
        } catch (Throwable ignored) {
            // 数量不是纯数字时跳过，不影响主流程
        }
    }

    /**
     * 当前账号的农场模块结束时：输出该账号「当天 0 点至今」的肥料累计。
     * <p>桶不清零——一天内多轮执行时每轮输出的都是截至此刻的今日累计，跨零点自动从头计。
     * <p>庄园小鸡、蚂蚁新村等来源也并入同一账号的桶，只要农场模块跑过就会一并输出；
     * 当天该账号还没有任何收益时不输出。
     */
    public static synchronized void logAccountSummary() {
        ensureLoaded();
        rollOverIfNewDay();
        String label = accountLabel();
        int[] gain = DAY_GAINS.get(label);
        if (gain == null) {
            return;
        }
        String text = "农场肥料汇总📊[" + label + "今日获得:" + gain[0] + "g/" + gain[1] + "次]";
        // 运行日志与农场分类日志各写一份：轮末汇总要看全貌时不必切分类页
        Log.record(text);
        Log.farm(text);
        save();
    }
}
