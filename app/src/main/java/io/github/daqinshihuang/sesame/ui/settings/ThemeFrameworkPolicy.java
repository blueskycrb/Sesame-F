package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 「外观 → 主题」框架加强的纯 JVM 策略。
 *
 * <p>覆盖主题页与在线主题页共用的操作门禁、主题展示名清洗与切换 / 导入 / 删除结果文案。
 * 主题包来自第三方 zip，name 只保证长度与 trim，可能带换行/控制字符；直接拼进 Toast
 * 或确认弹窗会破坏排版。切换/导入/删除的失败分支也需要统一文案，避免各写一份漂移。
 */
public final class ThemeFrameworkPolicy {

    /** 提示文案里主题名的最大显示长度，超出截断并加省略号。 */
    public static final int MAX_DISPLAY_NAME_LENGTH = 16;

    private static final String FALLBACK_NAME = "未命名主题";

    private ThemeFrameworkPolicy() {
    }

    /**
     * 主题展示名清洗：把控制字符与 Unicode 行分隔符当空白，压缩连续空白，
     * 超长截断；空值回退「未命名主题」。
     */
    public static String displayName(String raw) {
        if (raw == null) return FALLBACK_NAME;
        StringBuilder sb = new StringBuilder();
        boolean lastSpace = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (Character.isISOControl(c) || c == '\u2028' || c == '\u2029') {
                c = ' ';
            }
            if (Character.isWhitespace(c)) {
                if (sb.length() > 0 && !lastSpace) sb.append(' ');
                lastSpace = true;
                continue;
            }
            lastSpace = false;
            sb.append(c);
        }
        String cleaned = sb.toString().trim();
        if (cleaned.isEmpty()) return FALLBACK_NAME;
        if (cleaned.length() <= MAX_DISPLAY_NAME_LENGTH) return cleaned;
        return cleaned.substring(0, MAX_DISPLAY_NAME_LENGTH - 1) + "…";
    }

    /** 是否允许发起切换 / 导入 / 删除 / 覆盖确认：忙碌或有待确认的覆盖导入时一律拒绝。 */
    public static boolean canStartAction(boolean busy, boolean hasPendingConfirm) {
        return !busy && !hasPendingConfirm;
    }

    /** 忙碌或有待确认导入时仍点了导入：给出明确提示，而不是悄悄丢弃选中的文件。 */
    public static String busyText() {
        return "正在处理其他主题操作，请稍后再试";
    }

    public static String switchSuccessText(String name) {
        return "已切换为「" + displayName(name) + "」";
    }

    public static String switchFailedText(String name) {
        return "切换主题失败，已保留「" + displayName(name) + "」";
    }

    public static String importDoneText(String name) {
        return "已导入并应用「" + displayName(name) + "」";
    }

    /** 删除成功文案：删除的是当前启用主题时明确告知已回退。 */
    public static String deleteDoneText(String name, boolean wasActive) {
        if (wasActive) {
            return "已删除「" + displayName(name) + "」，已回退到默认主题";
        }
        return "已删除「" + displayName(name) + "」";
    }

    public static String deleteMissingText() {
        return "主题不存在或已删除";
    }

    public static String deleteFailedText() {
        return "删除失败";
    }

    public static String importFailedFallbackText() {
        return "导入失败";
    }

    public static String openOnlineFailedText() {
        return "无法打开在线主题页面";
    }
}
