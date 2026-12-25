package io.github.daqinshihuang.sesame.ui.home;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 「首页」主题历史数据策略：按日历史的解析/编码/清理、多账号历史聚合、今日覆盖、会员积分按日合并。
 *
 * <p>现状问题（{@code HomeStyles.recordDay/history}、{@code ThemeHostBridge.buildIllustratedHistories}）：
 * <ul>
 *   <li>{@code history()} 对每条偏好都 {@code split(',').map { it.toInt() }[0..3]}，
 *       损坏 / 缺列 / 非数字行会整表抛异常，靠外层 {@code runCatching} 逐条吞掉；</li>
 *   <li>{@code recordDay()} 只在 {@code sp.all.size > 365} 时才清理旧日期，
 *       且用字符串比较，垃圾 key 永远留下；日界用 {@code LocalDate.now()} 默认时区，与主题历史（上海时区）不一致；</li>
 *   <li>合计页聚合与「今日肥料回退」在每个分页里重复 {@code mapNotNull{}.distinct()} 和重复读同一账号文件
 *       （O(页数 × 账号数) 次读盘）。</li>
 * </ul>
 *
 * <p>纯逻辑，无 Android / Xposed 依赖；日期统一为 {@code yyyy-MM-dd} 字符串 key，值为 int[]。
 */
public final class HomeHistoryPolicy {

    /** 按日历史 CSV 列数：收 / 帮 / 浇 / 浇水次数。 */
    public static final int ROW_SIZE = 4;
    /** 默认保留天数。 */
    public static final int KEEP_DAYS = 365;
    /** 按日历史 int[] 中「未知」的哨兵（如该日未记肥料）。 */
    public static final int UNKNOWN = -1;

    private HomeHistoryPolicy() {
    }

    /** 解析偏好里的历史行（{@code "30,12,5,3"}）：严格 4 列、全为整数、负数按 0 处理；非法返回 null。 */
    public static int[] parseRow(String raw) {
        if (raw == null) {
            return null;
        }
        String[] parts = raw.trim().split(",", -1);
        if (parts.length != ROW_SIZE) {
            return null;
        }
        int[] out = new int[ROW_SIZE];
        for (int i = 0; i < ROW_SIZE; i++) {
            String p = parts[i].trim();
            if (p.isEmpty()) {
                return null;
            }
            try {
                out[i] = Math.max(0, Integer.parseInt(p));
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return out;
    }

    /** 编码一行历史；null / 不足 4 列按 0 填充，负数按 0 处理。 */
    public static String encodeRow(int[] values) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ROW_SIZE; i++) {
            if (i > 0) {
                sb.append(',');
            }
            int v = values != null && i < values.length ? Math.max(0, values[i]) : 0;
            sb.append(v);
        }
        return sb.toString();
    }

    /**
     * 找出应清理的历史 key：只处理能解析为 {@code yyyy-MM-dd} 且早于 {@code today - keepDays} 的 key；
     * 无法解析的 key 原样保留（可能是其它版本写入的标记，不擅自删除）。
     */
    public static List<String> staleKeys(Collection<String> keys, LocalDate today, int keepDays) {
        List<String> out = new ArrayList<>();
        if (keys == null || today == null) {
            return out;
        }
        LocalDate cutoff = today.minusDays(Math.max(0, keepDays));
        for (String key : keys) {
            if (key == null) {
                continue;
            }
            LocalDate date;
            try {
                date = LocalDate.parse(key.trim());
            } catch (RuntimeException e) {
                continue;
            }
            if (date.isBefore(cutoff)) {
                out.add(key);
            }
        }
        return out;
    }

    /** 去重后的有效 uid 列表（保序，过滤 null / 空白），避免循环里反复 distinct()。 */
    public static List<String> distinctUids(Collection<String> uids) {
        List<String> out = new ArrayList<>();
        if (uids == null) {
            return out;
        }
        Set<String> seen = new HashSet<>();
        for (String uid : uids) {
            if (uid == null || uid.trim().isEmpty()) {
                continue;
            }
            if (seen.add(uid)) {
                out.add(uid);
            }
        }
        return out;
    }

    /**
     * 合计页：把多个账号的按日历史按日期相加。
     * 每个值为 {@code int[]{collected, fertilizer}}，字段为 {@link #UNKNOWN}（-1）表示该账号该日未知、不参与相加；
     * 所有账号都未知的日期不出现在结果里；结果中未知字段保持 -1。
     */
    public static Map<String, int[]> aggregateDays(Collection<Map<String, int[]>> perUid) {
        Map<String, int[]> out = new HashMap<>();
        if (perUid == null) {
            return out;
        }
        for (Map<String, int[]> days : perUid) {
            if (days == null) {
                continue;
            }
            for (Map.Entry<String, int[]> e : days.entrySet()) {
                String key = e.getKey();
                int[] row = e.getValue();
                if (key == null || row == null || row.length < 2) {
                    continue;
                }
                boolean knownCollected = row[0] >= 0;
                boolean knownFertilizer = row[1] >= 0;
                if (!knownCollected && !knownFertilizer) {
                    continue;
                }
                int[] acc = out.get(key);
                if (acc == null) {
                    acc = new int[]{UNKNOWN, UNKNOWN};
                    out.put(key, acc);
                }
                if (knownCollected) {
                    acc[0] = acc[0] < 0 ? row[0] : HomeStatsPolicy.saturatingAdd(acc[0], row[0]);
                }
                if (knownFertilizer) {
                    acc[1] = acc[1] < 0 ? row[1] : HomeStatsPolicy.saturatingAdd(acc[1], row[1]);
                }
            }
        }
        return out;
    }

    /**
     * 用当天统计快照覆盖今日一行（返回新 map，不改入参）：
     * {@code collected} 以快照为准；肥料优先保留历史已有的值，未知时才使用 {@code fallbackFertilizer}（可为 null）。
     */
    public static Map<String, int[]> withToday(Map<String, int[]> days, String todayKey,
                                               int collected, Integer fallbackFertilizer) {
        Map<String, int[]> out = new HashMap<>();
        if (days != null) {
            out.putAll(days);
        }
        if (todayKey == null) {
            return out;
        }
        int[] existing = out.get(todayKey);
        int fertilizer = existing != null && existing.length > 1 && existing[1] >= 0
                ? existing[1] : UNKNOWN;
        if (fertilizer < 0 && fallbackFertilizer != null && fallbackFertilizer >= 0) {
            fertilizer = fallbackFertilizer;
        }
        out.put(todayKey, new int[]{Math.max(0, collected), fertilizer});
        return out;
    }

    /**
     * 合计页：合并各账号的会员积分按日收益（只累加 > 0 的值，深度按日期相加）。
     */
    public static Map<String, Integer> mergeEarned(Collection<Map<String, Integer>> perUid) {
        Map<String, Integer> out = new HashMap<>();
        if (perUid == null) {
            return out;
        }
        for (Map<String, Integer> days : perUid) {
            if (days == null) {
                continue;
            }
            for (Map.Entry<String, Integer> e : days.entrySet()) {
                String key = e.getKey();
                Integer value = e.getValue();
                if (key == null || value == null || value <= 0) {
                    continue;
                }
                Integer acc = out.get(key);
                out.put(key, acc == null ? value : HomeStatsPolicy.saturatingAdd(acc, value));
            }
        }
        return out;
    }

    /** 可空余额相加：null / 负数视为未知，两端都未知仍返回 null。 */
    public static Integer sumKnown(Integer acc, Integer value) {
        if (value == null || value < 0) {
            return acc;
        }
        if (acc == null) {
            return value;
        }
        return HomeStatsPolicy.saturatingAdd(acc, value);
    }
}
