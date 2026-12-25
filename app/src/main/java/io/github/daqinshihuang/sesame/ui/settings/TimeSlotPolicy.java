package io.github.daqinshihuang.sesame.ui.settings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.TreeSet;

/**
 * 设置页时间列表/时间窗口的纯逻辑：清洗、去重、排序、上限与窗口文本。
 *
 * <p>基线时间列表没有上限、也不清洗非法项，重复添加只能靠 UI 的 {@code picked !in times} 兜底；
 * 这里集中处理并保持「无变化时返回传入的同一个列表实例」，UI 可据此跳过状态更新与提示。
 */
public final class TimeSlotPolicy {

    /** 一天最多 24 个整点/时间点已足够覆盖所有执行时间点需求，避免列表无限增长。 */
    public static final int MAX_SLOTS = 24;

    private TimeSlotPolicy() {
    }

    /** 清洗并去重排序：丢弃非法项，统一为 HHmm。 */
    public static List<String> normalize(List<String> raw) {
        TreeSet<String> set = new TreeSet<>();
        if (raw != null) {
            for (String item : raw) {
                int minutes = SettingTimeCodec.parseMinutes(item, -1);
                if (minutes >= 0) set.add(SettingTimeCodec.format(minutes));
                if (set.size() >= MAX_SLOTS) break;
            }
        }
        return new ArrayList<>(set);
    }

    /**
     * 追加一个时间点。非法、已存在或达到上限时返回原列表实例（便于调用方判等）。
     */
    public static List<String> add(List<String> current, String time, int max) {
        List<String> base = current == null ? Collections.<String>emptyList() : current;
        int minutes = SettingTimeCodec.parseMinutes(time, -1);
        if (minutes < 0) return base;
        String normalized = SettingTimeCodec.format(minutes);
        int limit = max <= 0 ? MAX_SLOTS : max;
        if (base.contains(normalized) || base.size() >= limit) return base;
        List<String> next = new ArrayList<>(base);
        next.add(normalized);
        Collections.sort(next);
        return next;
    }

    /** 删除指定下标；下标越界时返回原列表实例。 */
    public static List<String> removeAt(List<String> current, int index) {
        if (current == null || index < 0 || index >= current.size()) return current;
        List<String> next = new ArrayList<>(current);
        next.remove(index);
        return next;
    }

    /** 时间窗口的存储值：起止都填写才落成 "start-end"，否则空串（表示未设置）。 */
    public static String windowValue(String start, String end) {
        boolean hasStart = start != null && !start.trim().isEmpty();
        boolean hasEnd = end != null && !end.trim().isEmpty();
        return hasStart && hasEnd ? start.trim() + "-" + end.trim() : "";
    }

    /** 时间窗口的展示摘要：已选一端时也显示，避免时间盘选择后看起来没有变化。 */
    public static String windowSummary(String start, String end, String emptyLabel) {
        boolean hasStart = start != null && !start.trim().isEmpty();
        boolean hasEnd = end != null && !end.trim().isEmpty();
        if (!hasStart && !hasEnd) return emptyLabel;
        if (!hasStart) return "未设置 - " + end.trim();
        if (!hasEnd) return start.trim() + " - 未设置";
        return start.trim() + " - " + end.trim();
    }
}
