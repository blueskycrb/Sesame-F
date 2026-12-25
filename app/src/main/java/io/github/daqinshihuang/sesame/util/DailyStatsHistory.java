package io.github.daqinshihuang.sesame.util;

import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 按账号、按自然日归档的主页统计历史（纯增量文件，按账号存放在各自数据目录下）。
 * <p>主包原有 {@code Statistics} 只保存今日/本月/今年三个聚合值，跨天直接归零，没有按日序列；
 * 主题首页的 7 天/30 天趋势图与区间汇总需要按日数据，因此这里在 {@link Statistics#save}
 * 跨天重置之前把昨天那份记下来，肥料则跟随 {@link FarmFertilizerStats} 的当日累计更新。
 * <p>文件格式：{@code {"days":{"2026-12-17":{"collected":552,"fertilizer":315}}}}。
 * 字段缺省表示当天还没有该口径数据（界面显示为空缺而不是 0）。
 * <p>文件只保留最近 {@link #MAX_DAYS} 天，跨天写入时顺手裁掉更早的日期。
 * 读取失败只返回空表，绝不影响主流程与统计落盘。
 */
public final class DailyStatsHistory {

    private static final String TAG = DailyStatsHistory.class.getSimpleName();

    /** 保留天数：覆盖 30 天趋势与自定义较长区间，同时避免文件无限膨胀 */
    public static final int MAX_DAYS = 120;

    /** 缺失值哨兵：与真实值 0 区分开 */
    public static final int UNKNOWN = -1;

    private DailyStatsHistory() {
    }

    /** 某一天的历史记录；字段为 {@link #UNKNOWN} 表示当天未记录该口径 */
    public static final class DayRecord {
        public final int collected;
        public final int fertilizer;

        public DayRecord(int collected, int fertilizer) {
            this.collected = collected;
            this.fertilizer = fertilizer;
        }
    }

    private static String dateKey(int year, int month, int day) {
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day);
    }

    private static JSONObject readRoot(File file) {
        if (file == null) {
            return new JSONObject();
        }
        try {
            if (!file.exists()) {
                return new JSONObject();
            }
            String text = FileUtil.readFromFile(file);
            if (text == null || text.trim().isEmpty()) {
                return new JSONObject();
            }
            return new JSONObject(text);
        } catch (Throwable t) {
            Log.debug(TAG + " 读取历史失败: " + t);
            return new JSONObject();
        }
    }

    private static boolean writeRoot(File file, JSONObject root) {
        if (file == null) {
            return false;
        }
        try {
            return FileUtil.write2File(root.toString(), file);
        } catch (Throwable t) {
            Log.debug(TAG + " 写入历史失败: " + t);
            return false;
        }
    }

    /** 只保留最近 MAX_DAYS 天：ISO 日期字符串按字典序即时间序 */
    private static void prune(JSONObject days) {
        if (days == null || days.length() <= MAX_DAYS) {
            return;
        }
        List<String> keys = new ArrayList<>();
        for (Iterator<String> it = days.keys(); it.hasNext(); ) {
            keys.add(it.next());
        }
        Collections.sort(keys);
        int remove = keys.size() - MAX_DAYS;
        for (int i = 0; i < remove; i++) {
            days.remove(keys.get(i));
        }
    }

    /**
     * 记录某账号某一天的“收取能量”日终值（覆盖该日期已有值）。
     * <p>在 {@link Statistics#save} 检测到跨天、归零之前调用；月份/年份切换时旧日期同样有效。
     */
    public static synchronized void recordEnergy(String userId, int year, int month, int day, int collected) {
        if (userId == null || userId.isEmpty() || collected < 0) {
            return;
        }
        if (month < 1 || month > 12 || day < 1 || day > 31) {
            return;
        }
        try {
            File file = FileUtil.getDailyStatsFile(userId);
            JSONObject root = readRoot(file);
            JSONObject days = root.optJSONObject("days");
            if (days == null) {
                days = new JSONObject();
                root.put("days", days);
            }
            String key = dateKey(year, month, day);
            JSONObject entry = days.optJSONObject(key);
            if (entry == null) {
                entry = new JSONObject();
                days.put(key, entry);
            }
            entry.put("collected", collected);
            prune(days);
            writeRoot(file, root);
        } catch (Throwable t) {
            Log.debug(TAG + " recordEnergy 失败: " + t);
        }
    }

    /** 记录某账号某一天的“获取肥料”当日累计（覆盖该日期已有值） */
    public static synchronized void recordFertilizer(String userId, String date, int grams) {
        if (userId == null || userId.isEmpty() || date == null || date.isEmpty() || grams < 0) {
            return;
        }
        try {
            File file = FileUtil.getDailyStatsFile(userId);
            JSONObject root = readRoot(file);
            JSONObject days = root.optJSONObject("days");
            if (days == null) {
                days = new JSONObject();
                root.put("days", days);
            }
            JSONObject entry = days.optJSONObject(date);
            if (entry == null) {
                entry = new JSONObject();
                days.put(date, entry);
            }
            entry.put("fertilizer", grams);
            prune(days);
            writeRoot(file, root);
        } catch (Throwable t) {
            Log.debug(TAG + " recordFertilizer 失败: " + t);
        }
    }

    /**
     * 读取某账号的全部按日历史（日期 yyyy-MM-dd → DayRecord）。
     * 读取失败或文件不存在返回空表；不校验账号是否合法之外的任何状态。
     */
    public static synchronized Map<String, DayRecord> readDays(String userId) {
        Map<String, DayRecord> result = new TreeMap<>();
        if (userId == null || userId.isEmpty()) {
            return result;
        }
        try {
            JSONObject root = readRoot(FileUtil.getDailyStatsFile(userId));
            JSONObject days = root.optJSONObject("days");
            if (days == null) {
                return result;
            }
            for (Iterator<String> it = days.keys(); it.hasNext(); ) {
                String key = it.next();
                JSONObject entry = days.optJSONObject(key);
                if (entry == null) {
                    continue;
                }
                int collected = entry.has("collected") ? entry.optInt("collected", UNKNOWN) : UNKNOWN;
                int fertilizer = entry.has("fertilizer") ? entry.optInt("fertilizer", UNKNOWN) : UNKNOWN;
                result.put(key, new DayRecord(collected, fertilizer));
            }
        } catch (Throwable t) {
            Log.debug(TAG + " readDays 失败: " + t);
        }
        return result;
    }
}
