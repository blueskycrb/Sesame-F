package io.github.daqinshihuang.sesame.ui.settings;

import java.util.ArrayList;
import java.util.List;

/**
 * 定时任务时间输入策略。
 * <p>底层 {@code AccountSwitchConfig.normalizeScheduleTimes} 只认 2/4/6 位纯数字，
 * 非法/空时间会被静默丢弃：界面上保存成功，实际规则被删或时间少了。
 * 这里在保存前校验并给出明确提示，同时把常见的 {@code 7:30} 自动归一成 {@code 0730}。
 */
public final class ScheduleTimesPolicy {

    public static final String SEPARATOR = ",";
    public static final String FORMAT_HINT = "（支持 HH、HHmm、HHmmss，如 0730）";

    private ScheduleTimesPolicy() {
    }

    private static boolean allDigits(String s) {
        if (s.isEmpty()) return false;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') return false;
        }
        return true;
    }

    private static String pad2(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    /**
     * 归一化单个时间：支持 2/4/6 位纯数字，或 HH:mm / HH:mm:ss（全角冒号也算）。
     * 非法返回 null。
     */
    public static String normalizeToken(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replace('：', ':');
        if (s.isEmpty()) return null;
        if (s.indexOf(':') >= 0) {
            String[] parts = s.split(":", -1);
            if (parts.length < 2 || parts.length > 3) return null;
            for (String part : parts) {
                if (!allDigits(part)) return null;
            }
            int h = Integer.parseInt(parts[0]);
            int m = Integer.parseInt(parts[1]);
            int sec = parts.length == 3 ? Integer.parseInt(parts[2]) : -1;
            if (h > 23 || m > 59 || (sec >= 0 && sec > 59)) return null;
            return parts.length == 2 ? pad2(h) + pad2(m) : pad2(h) + pad2(m) + pad2(sec);
        }
        if (!allDigits(s)) return null;
        int len = s.length();
        if (len != 2 && len != 4 && len != 6) return null;
        int h = Integer.parseInt(s.substring(0, 2));
        int m = len >= 4 ? Integer.parseInt(s.substring(2, 4)) : 0;
        int sec = len == 6 ? Integer.parseInt(s.substring(4, 6)) : 0;
        if (h > 23 || m > 59 || sec > 59) return null;
        return s;
    }

    public static boolean isValidTime(String raw) {
        return normalizeToken(raw) != null;
    }

    /** 拆分并归一化，忽略空项与重复项；非法项被跳过（调用方应先 validate） */
    public static List<String> split(String raw) {
        List<String> out = new ArrayList<>();
        if (raw == null) return out;
        for (String item : raw.replace('，', ',').split(",")) {
            String token = normalizeToken(item);
            if (token != null && !out.contains(token)) out.add(token);
        }
        return out;
    }

    /** 列出所有非法输入项（保持原样，去重） */
    public static List<String> invalidTokens(String raw) {
        List<String> bad = new ArrayList<>();
        if (raw == null) return bad;
        for (String item : raw.replace('，', ',').split(",")) {
            String trimmed = item.trim();
            if (trimmed.isEmpty()) continue;
            if (normalizeToken(trimmed) == null && !bad.contains(trimmed)) bad.add(trimmed);
        }
        return bad;
    }

    /** 校验一个模块的时间输入：空 → 请填写；含非法项 → 格式提示；合法返回 null */
    public static String validate(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "请填写执行时间";
        List<String> bad = invalidTokens(raw);
        if (!bad.isEmpty()) {
            StringBuilder sb = new StringBuilder("时间格式不正确：");
            for (int i = 0; i < bad.size(); i++) {
                if (i > 0) sb.append("、");
                sb.append(bad.get(i));
            }
            sb.append(FORMAT_HINT);
            return sb.toString();
        }
        return null;
    }

    public static String join(List<String> tokens) {
        return tokens == null ? "" : String.join(SEPARATOR, tokens);
    }

    public static String savedText() {
        return "已保存";
    }

    public static String clearedText() {
        return "已清空该账号的定时任务";
    }
}
