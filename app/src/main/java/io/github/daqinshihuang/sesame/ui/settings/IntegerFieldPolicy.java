package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 数值型字段的区间、默认值与「已修改」判定。
 *
 * <p>基线里没有上界的字段用当前值推算上界（{@code maxOf(0, current, rangeStart + 1000)}），
 * 每次进入范围都不一样；界面也不展示默认值，看不出哪些项被改过，也没有单项恢复默认。
 */
public final class IntegerFieldPolicy {

    private IntegerFieldPolicy() {
    }

    /**
     * 稳定的可调区间。
     * <p>有显式上下限就用显式值；缺上限时按当前持久值向上取整到千位，至少留 1000 的跨度。
     * 同样的输入永远得到同样的区间，不会因为当时滑块停在哪而漂移。
     */
    public static int[] range(Integer min, Integer max, int current) {
        int start = min != null ? min : Math.min(0, current);
        int end;
        if (max != null) {
            end = max;
        } else {
            int base = Math.max(0, current);
            int rounded = ((base + 999) / 1000) * 1000;
            end = Math.max(start + 1000, rounded);
        }
        if (end < start) end = start;
        return new int[]{start, end};
    }

    public static int clamp(int value, int start, int end) {
        if (value < start) return start;
        if (value > end) return end;
        return value;
    }

    public static boolean isModified(int value, Integer defaultValue) {
        return defaultValue != null && defaultValue != value;
    }

    /** 摘要：备注（如 -1 语义） · 默认值 · 已修改 */
    public static String summary(Integer defaultValue, boolean modified, String note) {
        StringBuilder sb = new StringBuilder();
        if (note != null && !note.isEmpty()) sb.append(note);
        if (defaultValue != null) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("默认 ").append(defaultValue);
        }
        if (modified) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("已修改");
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    /** 恢复默认按钮文案；无默认值时为 null（不展示按钮） */
    public static String resetText(Integer defaultValue) {
        return defaultValue == null ? null : "恢复默认值（" + defaultValue + "）";
    }
}
