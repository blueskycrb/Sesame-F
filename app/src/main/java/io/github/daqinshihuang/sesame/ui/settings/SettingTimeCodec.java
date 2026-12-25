package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 设置页时间字段的解析/格式化。
 *
 * <p>基线 {@code showTimePicker} 把输入直接 filter 出数字后 {@code take(2)} / {@code drop(2)}：
 * "8:00" 会变成 "800"，前两位 "80" 被 coerce 成 23 点，实际得到 23:00。这里按「有冒号按冒号拆，
 * 没冒号按 1~4 位数字拆」统一处理，非法值回退到调用方给的默认值（通常是当前时间）。
 */
public final class SettingTimeCodec {

    private SettingTimeCodec() {
    }

    /**
     * 解析 HHmm 形式时间（兼容 "0800" / "800" / "8:00" / "8"），返回一天内的分钟数。
     * 空串、格式非法、越界（24:00、08:60 等）返回 {@code fallback}。
     */
    public static int parseMinutes(String raw, int fallback) {
        if (raw == null) return fallback;
        String s = raw.trim();
        if (s.isEmpty()) return fallback;
        s = s.replace('：', ':');
        int hour;
        int minute;
        int colon = s.indexOf(':');
        if (colon >= 0) {
            if (s.indexOf(':', colon + 1) >= 0) return fallback;
            hour = parsePart(s.substring(0, colon), -1);
            minute = parsePart(s.substring(colon + 1), -1);
        } else {
            StringBuilder digits = new StringBuilder();
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                if (c >= '0' && c <= '9') {
                    digits.append(c);
                } else if (!Character.isWhitespace(c)) {
                    return fallback;
                }
            }
            int len = digits.length();
            if (len == 0) return fallback;
            if (len <= 2) {
                hour = Integer.parseInt(digits.toString());
                minute = 0;
            } else if (len == 3) {
                hour = digits.charAt(0) - '0';
                minute = Integer.parseInt(digits.substring(1));
            } else if (len == 4) {
                hour = Integer.parseInt(digits.substring(0, 2));
                minute = Integer.parseInt(digits.substring(2));
            } else {
                return fallback;
            }
        }
        if (hour < 0 || hour > 23 || minute < 0 || minute > 59) return fallback;
        return hour * 60 + minute;
    }

    /** 是否为合法时间字符串（不依赖外部默认值）。 */
    public static boolean isValid(String raw) {
        return parseMinutes(raw, -1) >= 0;
    }

    /** 分钟数格式化为稳定的 4 位 HHmm。 */
    public static String format(int minutes) {
        int m = minutes < 0 ? 0 : minutes % 1440;
        return String.format(java.util.Locale.US, "%02d%02d", m / 60, m % 60);
    }

    private static int parsePart(String part, int fallback) {
        String p = part.trim();
        if (p.isEmpty()) return fallback;
        for (int i = 0; i < p.length(); i++) {
            char c = p.charAt(i);
            if (c < '0' || c > '9') return fallback;
        }
        try {
            return Integer.parseInt(p);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
