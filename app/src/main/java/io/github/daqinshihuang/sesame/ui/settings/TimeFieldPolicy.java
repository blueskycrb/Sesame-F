package io.github.daqinshihuang.sesame.ui.settings;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 时间列表字段（定时执行/唤醒/切号时刻）的识别、展示与原地编辑。
 *
 * <p>基线问题：只能用 field.code 白名单判断（新模块加时间字段会退化成普通文本编辑）、
 * 摘要直接拼原始串（旧配置 {@code 8:00-20:00} 原样显示）、列表项只能删了再重加。
 */
public final class TimeFieldPolicy {

    /** 历史上已知的时间列表字段编码，继续保留以兼容老配置 */
    private static final Set<String> LEGACY_TIME_LIST_CODES = new HashSet<>(Arrays.asList(
            "execAtTimeList", "wakenAtTimeList", "accountSwitchScheduleTimes"));

    private TimeFieldPolicy() {
    }

    /**
     * 判断一个 LIST 字段是否应按「时间列表」编辑。
     * <p>编码命中历史名单直接算；否则要求名称/描述带时间语义，且现有取值都长得像时间（空列表按时间语义算）。
     */
    public static boolean isTimeList(String code, String name, String description, List<String> values) {
        if (code != null && LEGACY_TIME_LIST_CODES.contains(code)) return true;
        boolean hinted = containsAny(name, "时间", "时刻") || containsAny(description, "时间", "时刻", "HHmm", "HH:mm");
        if (!hinted) return false;
        if (values == null || values.isEmpty()) return true;
        for (String value : values) {
            if (value == null || (!looksLikeTime(value) && !looksLikeTimeRange(value))) return false;
        }
        return true;
    }

    private static boolean containsAny(String text, String... keys) {
        if (text == null) return false;
        for (String key : keys) {
            if (text.contains(key)) return true;
        }
        return false;
    }

    private static boolean isDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    /** 支持 HH、H:MM、HHmm、HHmmss（以及带冒号形式）；小时 0-23、分钟秒 0-59 */
    public static boolean looksLikeTime(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        if (s.isEmpty()) return false;
        if (s.indexOf(':') >= 0) {
            String[] parts = s.split(":");
            if (parts.length < 2 || parts.length > 3) return false;
            if (!isDigits(parts[0])) return false;
            int h = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]);
            if (parts[0].length() > 2 || parts[1].length() > 2 || h > 23 || m > 59) return false;
            if (parts.length == 3) {
                if (!isDigits(parts[2]) || parts[2].length() > 2 || Integer.parseInt(parts[2]) > 59) return false;
            }
            return true;
        }
        if (!isDigits(s)) return false;
        if (s.length() == 1 || s.length() == 2) return Integer.parseInt(s) <= 23;
        if (s.length() == 3 || s.length() == 4) {
            int h = Integer.parseInt(s.substring(0, s.length() - 2));
            int m = Integer.parseInt(s.substring(s.length() - 2));
            return h <= 23 && m <= 59;
        }
        if (s.length() == 5 || s.length() == 6) {
            int h = Integer.parseInt(s.substring(0, s.length() - 4));
            int m = Integer.parseInt(s.substring(s.length() - 4, s.length() - 2));
            int sec = Integer.parseInt(s.substring(s.length() - 2));
            return h <= 23 && m <= 59 && sec <= 59;
        }
        return false;
    }

    /** 判断 HHmm-HHmm / HH:mm-HH:mm 时间段。 */
    public static boolean looksLikeTimeRange(String raw) {
        if (raw == null) return false;
        String s = raw.trim();
        int separator = s.indexOf('-');
        if (separator <= 0 || separator >= s.length() - 1 || s.indexOf('-', separator + 1) >= 0) return false;
        return looksLikeTime(s.substring(0, separator)) && looksLikeTime(s.substring(separator + 1));
    }

    /** 展示用：统一格式化成 HHmm（HHmmss 保留秒），无法识别的原样返回 */
    public static String formatTime(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        if (looksLikeTimeRange(s)) {
            int separator = s.indexOf('-');
            return formatTime(s.substring(0, separator)) + "-" + formatTime(s.substring(separator + 1));
        }
        if (!looksLikeTime(s)) return raw;
        String digits = s.replace(":", "");
        if (digits.length() <= 2) {
            return pad2(Integer.parseInt(digits)) + "00";
        }
        if (digits.length() == 3 || digits.length() == 4) {
            return pad2(Integer.parseInt(digits.substring(0, digits.length() - 2)))
                    + digits.substring(digits.length() - 2);
        }
        int h = Integer.parseInt(digits.substring(0, digits.length() - 4));
        return pad2(h) + digits.substring(digits.length() - 4);
    }

    private static String pad2(int value) {
        return value < 10 ? "0" + value : String.valueOf(value);
    }

    public static String listSummary(List<String> times) {
        if (times == null || times.isEmpty()) return "未设置";
        List<String> formatted = new ArrayList<>(times.size());
        for (String time : times) {
            formatted.add(formatTime(time));
        }
        return String.join(", ", formatted);
    }

    /** 原地替换第 index 项；下标越界或时间非法返回原列表（同一个引用，便于调用方判断是否变化） */
    public static List<String> replaceAt(List<String> current, int index, String time) {
        if (current == null || time == null) return current;
        if (index < 0 || index >= current.size()) return current;
        if (current.get(index).equals(time)) return current;
        List<String> copy = new ArrayList<>(current);
        copy.set(index, time);
        return copy;
    }
}
