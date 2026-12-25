package io.github.daqinshihuang.sesame.ui.home;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 「首页」统计展示策略：多账号排序、账号标签生成、累计值饱和相加。
 *
 * <p>现状问题（{@code MiuixMainActivity.refreshStatistics} / {@code Statistics.aggregate}）：
 * <ul>
 *   <li>排序比较器每次比较都回调 {@code UserIdMap.getAccountIndex}（内部可能读盘/写盘分配序号），
 *       O(n log n) 次比较会重复计算；且首次出现的 uid 会被顺带分配新序号，
 *       对「只有统计文件、已不在账号列表」的历史目录也会占号；</li>
 *   <li>账号标签在比较/渲染时反复拼装，超长昵称会撑爆卡片布局，同名/空名账号缺乏兜底；</li>
 *   <li>「全部账号合计」直接把各账号 int 相加，账号多、历史累计大时会 int 溢出显示负数。</li>
 * </ul>
 *
 * <p>纯逻辑，无 Android / Xposed 依赖。
 */
public final class HomeStatsPolicy {

    /** 账号显示名最大码点数，超出截断并补省略号，防止超长昵称撑爆统计卡片。 */
    public static final int MAX_NAME_CODE_POINTS = 16;

    private HomeStatsPolicy() {
    }

    /** null 表示合计。已登录时先展示本人，第二页合计，其余账号沿用原排序。 */
    public static List<String> pageOrder(List<String> sortedUids, String loginUid) {
        List<String> pages = new ArrayList<>();
        if (loginUid != null && loginUid.matches("[0-9]{1,32}")) {
            pages.add(loginUid);
        }
        pages.add(null);
        for (String uid : sortedUids) {
            if (!uid.equals(pages.get(0))) pages.add(uid);
        }
        return pages;
    }

    /** int 相加并饱和到 int 范围：累加值不会被溢出翻负。 */
    public static int saturatingAdd(int a, int b) {
        long sum = (long) a + (long) b;
        if (sum > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        if (sum < Integer.MIN_VALUE) {
            return Integer.MIN_VALUE;
        }
        return (int) sum;
    }

    /**
     * 多账号分页排序：账号切换配置顺序优先 → 固定账号序号 → uid 字典序。
     * 顺序表缺失（null / 负数）与序号缺失（null / 非正数）都排到最后，保证结果确定可复现。
     */
    public static List<String> sortUids(Collection<String> uids,
                                        Map<String, Integer> configuredOrder,
                                        Map<String, Integer> serials) {
        List<String> list = new ArrayList<>();
        if (uids != null) {
            for (String uid : uids) {
                if (uid != null && !uid.trim().isEmpty()) {
                    list.add(uid);
                }
            }
        }
        Collections.sort(list, comparator(configuredOrder, serials));
        return list;
    }

    /** 供调用方复用同一比较规则（如外部已持有列表）。 */
    public static Comparator<String> comparator(final Map<String, Integer> configuredOrder,
                                                final Map<String, Integer> serials) {
        return new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                int orderA = orderOf(configuredOrder, a);
                int orderB = orderOf(configuredOrder, b);
                if (orderA != orderB) {
                    return orderA < orderB ? -1 : 1;
                }
                int serialA = serialOf(serials, a);
                int serialB = serialOf(serials, b);
                if (serialA != serialB) {
                    return serialA < serialB ? -1 : 1;
                }
                String left = a == null ? "" : a;
                String right = b == null ? "" : b;
                return left.compareTo(right);
            }
        };
    }

    private static int orderOf(Map<String, Integer> map, String uid) {
        if (map == null || uid == null) {
            return Integer.MAX_VALUE;
        }
        Integer v = map.get(uid);
        return v == null || v < 0 ? Integer.MAX_VALUE : v;
    }

    private static int serialOf(Map<String, Integer> map, String uid) {
        if (map == null || uid == null) {
            return Integer.MAX_VALUE;
        }
        Integer v = map.get(uid);
        return v == null || v <= 0 ? Integer.MAX_VALUE : v;
    }

    /**
     * 生成首页分页标签，如「小明 · 账号2」；昵称为空回退脱敏名，仍为空或与序号同名时只显示「账号N」。
     * 传入 {@code usedLabels} 时对重名标签追加序号后缀（如 {@code (2)}），保证分页可区分。
     */
    public static String pageLabel(String displayName, String maskedName, int serial,
                                   Set<String> usedLabels) {
        String serialLabel = serial > 0 ? "账号" + serial : "";
        String name = cleanName(displayName);
        if (name.isEmpty()) {
            name = cleanName(maskedName);
        }
        if (name.isEmpty() || name.equals(serialLabel)) {
            name = serialLabel.isEmpty() ? "账号" : serialLabel;
        }
        String label = serialLabel.isEmpty() || name.equals(serialLabel)
                ? name : name + " · " + serialLabel;
        if (usedLabels == null) {
            return label;
        }
        String candidate = label;
        int n = 2;
        while (usedLabels.contains(candidate)) {
            candidate = label + " (" + n + ")";
            n++;
        }
        usedLabels.add(candidate);
        return candidate;
    }

    /** 清洗显示名：去控制字符、折叠空白、按码点截断。 */
    static String cleanName(String raw) {
        if (raw == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        boolean lastSpace = false;
        for (int i = 0; i < raw.length(); ) {
            int cp = raw.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp)) {
                if (!lastSpace && sb.length() > 0) {
                    sb.append(' ');
                    lastSpace = true;
                }
                continue;
            }
            if (Character.isISOControl(cp)) {
                continue;
            }
            sb.appendCodePoint(cp);
            lastSpace = false;
        }
        String cleaned = sb.length() > 0 && sb.charAt(sb.length() - 1) == ' '
                ? sb.substring(0, sb.length() - 1) : sb.toString();
        if (cleaned.codePointCount(0, cleaned.length()) <= MAX_NAME_CODE_POINTS) {
            return cleaned;
        }
        int end = cleaned.offsetByCodePoints(0, MAX_NAME_CODE_POINTS);
        return cleaned.substring(0, end) + "…";
    }

    /** 新建去重集合（供 {@link #pageLabel} 使用）。 */
    public static Set<String> newUsedLabels() {
        return new HashSet<>();
    }
}
