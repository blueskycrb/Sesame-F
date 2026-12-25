package io.github.daqinshihuang.sesame.ui.settings;

import java.util.ArrayList;
import java.util.List;

/**
 * 设置页全局字段搜索的查询规范化与结果上限。
 *
 * <p>基线把全部命中一次性塞进 {@code Column} 逐行创建 Composable：搜「任务」「时间」这类高频词
 * 可命中上百条，单帧布局明显变慢，也没有任何截断提示。这里统一折叠空白并限制展示条数；
 * 结果仍来自按字段索引的过滤，排序保持原顺序（分组顺序 → 模型顺序）。
 */
public final class SettingSearchPolicy {

    /** 单屏一次最多展示的命中条数；超出时提示补充关键字。 */
    public static final int MAX_RESULTS = 60;

    private SettingSearchPolicy() {
    }

    /** 去首尾空白，把连续空白（含全角空格、BOM）折叠成单个空格。 */
    public static String normalizeQuery(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        boolean pendingSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isWhitespace(c) || c == '\u3000' || c == '\uFEFF') {
                if (sb.length() > 0) pendingSpace = true;
            } else {
                if (pendingSpace) {
                    sb.append(' ');
                    pendingSpace = false;
                }
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 截取前 max 条；未超出时返回原列表实例。 */
    public static <T> List<T> limit(List<T> all, int max) {
        if (all == null) return new ArrayList<>();
        int limit = max <= 0 ? MAX_RESULTS : max;
        if (all.size() <= limit) return all;
        return new ArrayList<>(all.subList(0, limit));
    }

    public static boolean isTruncated(int total, int shown) {
        return total > shown;
    }

    /** 截断提示文案，直接给设置页渲染。 */
    public static String truncatedHint(int total, int shown) {
        if (!isTruncated(total, shown)) return "";
        return "共 " + total + " 项，仅显示前 " + shown + " 项，请补充关键字缩小范围";
    }
}
