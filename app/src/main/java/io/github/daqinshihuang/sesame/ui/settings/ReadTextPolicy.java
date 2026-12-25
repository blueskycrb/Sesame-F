package io.github.daqinshihuang.sesame.ui.settings;

/**
 * READ_TEXT / URL_TEXT 字段（只读文本、链接）的展示与点击策略。
 *
 * <p>基线这两类字段只是静态 ArrowPreference：不能复制、URL 不能打开、长文本没有展开入口。
 */
public final class ReadTextPolicy {

    /** 摘要最多展示的字符数，超过时截断并加省略号 */
    public static final int SUMMARY_MAX = 120;

    private ReadTextPolicy() {
    }

    public static boolean isUrl(String type, String value) {
        return "URL_TEXT".equals(type) && value != null && !value.trim().isEmpty();
    }

    /** 补全协议头：用户配置里可能只写了 host/path */
    public static String normalizeUrl(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return "";
        String lower = trimmed.toLowerCase(java.util.Locale.ROOT);
        if (lower.startsWith("http://") || lower.startsWith("https://")) return trimmed;
        return "https://" + trimmed;
    }

    /** 折叠空白并把换行压成空格，超长截断，便于一行展示 */
    public static String summary(String value) {
        if (value == null) return "";
        String flat = value.replace("\r", " ").replace("\n", " ").trim();
        if (flat.length() <= SUMMARY_MAX) return flat;
        return flat.substring(0, SUMMARY_MAX) + "…";
    }

    /** 原始文本是否会被截断（决定是否展示「展开全文」按钮） */
    public static boolean isLong(String value) {
        if (value == null) return false;
        String flat = value.replace("\r", " ").replace("\n", " ").trim();
        return flat.length() > SUMMARY_MAX;
    }

    public static String copyHint() {
        return "已复制";
    }

    public static String openHint() {
        return "已复制，正在打开链接";
    }
}
