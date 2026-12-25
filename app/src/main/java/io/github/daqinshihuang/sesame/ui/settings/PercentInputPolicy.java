package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 百分比输入框策略（主题 UI 比例 / 字体大小对话框）：
 * 原实现输入 5 时文本框仍显示 5、滑块被悄悄钳到 40%，既没有越界提示，
 * 也不回填实际生效值。这里统一做：过滤非数字、截断 3 位、判定越界、
 * 解析出最终生效值并给出提示文案。
 */
public final class PercentInputPolicy {

    public static final int MAX_DIGITS = 3;

    public enum State { EMPTY, OK, LOW, HIGH }

    private PercentInputPolicy() {
    }

    /** 仅保留数字并最多 3 位（与旧输入框的 take(3) 一致） */
    public static String filter(String raw) {
        if (raw == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < raw.length() && out.length() < MAX_DIGITS; i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') out.append(c);
        }
        return out.toString();
    }

    public static State state(String raw, int min, int max) {
        if (raw == null || raw.isEmpty()) return State.EMPTY;
        int value;
        try {
            value = Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            return State.EMPTY;
        }
        if (value < min) return State.LOW;
        if (value > max) return State.HIGH;
        return State.OK;
    }

    public static int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    /** 把输入框文本解析成最终生效值；为空/非法时退回滑块当前值 */
    public static int resolve(String raw, int fallback, int min, int max) {
        State state = state(raw, min, max);
        if (state == State.EMPTY) return clamp(fallback, min, max);
        return clamp(Integer.parseInt(raw), min, max);
    }

    /** 输入框下方提示；范围合法时返回 null（不显示提示） */
    public static String hint(String raw, int min, int max) {
        switch (state(raw, min, max)) {
            case LOW:
                return "低于下限 " + min + "%，将按 " + min + "% 生效";
            case HIGH:
                return "超过上限 " + max + "%，将按 " + max + "% 生效";
            case EMPTY:
                return "请输入 " + min + "–" + max + " 之间的整数";
            default:
                return null;
        }
    }

    /** 确定保存时若发生过钳制，弹一次提示告知实际生效值 */
    public static String clampedToast(String raw, int applied, int min, int max) {
        State state = state(raw, min, max);
        if (state == State.LOW || state == State.HIGH) {
            return "输入超出范围，已按 " + applied + "% 保存";
        }
        return null;
    }
}
