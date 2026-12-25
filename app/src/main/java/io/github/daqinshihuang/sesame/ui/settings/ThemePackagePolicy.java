package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 「外观 → 主题 → 主题包」加强的纯 JVM 策略。
 *
 * <p>主题包是第三方 zip，theme.json 里除受 schema 约束的字段外，UI 树的 props 可携带任意
 * JSON 值；若不加深度/宽度/长度预算，恶意或畸形的主题包会让解析、渲染与序列化环节耗尽内存。
 * 主题名、作者、更新说明等文本字段也可能夹带控制字符与换行，直接拼进确认弹窗/Toast 会破坏排版。
 * 本类把解析预算、文本清洗、导出文件名与导入/导出文案集中到一处，供 ThemeParser、ThemeStore
 * 与主题页复用。
 */
public final class ThemePackagePolicy {

    /** props 内嵌套容器最大深度 */
    public static final int MAX_PROPS_DEPTH = 8;
    /** 单个组件 props 最多键数 */
    public static final int MAX_PROPS_KEYS = 64;
    /** props 键名最大长度 */
    public static final int MAX_PROPS_KEY_LENGTH = 48;
    /** props 内单个字符串最大长度 */
    public static final int MAX_PROPS_STRING_LENGTH = 4096;
    /** props 内单个数组最多元素数 */
    public static final int MAX_PROPS_ARRAY_ITEMS = 64;
    /** zip 条目路径最大段数 */
    public static final int MAX_ZIP_PATH_SEGMENTS = 12;
    /** zip 条目路径最大长度 */
    public static final int MAX_ZIP_PATH_LENGTH = 80;
    /** 导出文件名里 id/版本的最大长度 */
    public static final int MAX_EXPORT_NAME_LENGTH = 40;
    /** 弹窗内展示文本的最大长度 */
    public static final int MAX_DIALOG_TEXT_LENGTH = 180;

    private static final String FALLBACK_NAME = "未命名主题";
    private static final String FALLBACK_FILE_NAME = "untitled";
    private static final String FALLBACK_VERSION = "1.0";

    private ThemePackagePolicy() {
    }

    /**
     * 清洗文本：把控制字符与 Unicode 行分隔符当空白，压缩连续空白并 trim。
     * 不改变合法 ASCII 标识（id/key/binding/颜色值等仍会经过各自的正则校验）。
     */
    public static String cleanText(String raw) {
        if (raw == null) return "";
        StringBuilder sb = new StringBuilder(raw.length());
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
        return sb.toString().trim();
    }

    /** 供弹窗/Toast 展示：清洗后超长截断并加省略号，空值回退「未命名主题」。 */
    public static String displayText(String raw, int maxLength) {
        String cleaned = cleanText(raw);
        if (cleaned.isEmpty()) return FALLBACK_NAME;
        int limit = maxLength > 1 ? maxLength : MAX_DIALOG_TEXT_LENGTH;
        if (cleaned.length() <= limit) return cleaned;
        return cleaned.substring(0, limit - 1) + "…";
    }

    /** 版本号格式：可选 v/V 前缀 + 1~4 段数字 + 可选预发布后缀。 */
    public static boolean isValidVersion(String value) {
        if (value == null) return false;
        String s = cleanText(value);
        if (s.isEmpty() || s.length() > 24) return false;
        int suffix = s.indexOf('-');
        String core = suffix >= 0 ? s.substring(0, suffix) : s;
        String tail = suffix >= 0 ? s.substring(suffix + 1) : "";
        if (core.startsWith("v") || core.startsWith("V")) core = core.substring(1);
        if (core.isEmpty()) return false;
        String[] parts = core.split("\\.", -1);
        if (parts.length < 1 || parts.length > 4) return false;
        for (String part : parts) {
            if (part.isEmpty() || part.length() > 6) return false;
            for (int i = 0; i < part.length(); i++) {
                if (part.charAt(i) < '0' || part.charAt(i) > '9') return false;
            }
        }
        if (suffix >= 0 && !tail.matches("[A-Za-z0-9._-]+")) return false;
        return true;
    }

    public static boolean isPropsDepthAllowed(int depth) {
        return depth <= MAX_PROPS_DEPTH;
    }

    public static boolean isPropsCountAllowed(int count) {
        return count <= MAX_PROPS_KEYS;
    }

    public static boolean isPropsKeyAllowed(String key) {
        return key != null && key.length() <= MAX_PROPS_KEY_LENGTH;
    }

    public static boolean isPropsStringAllowed(String value) {
        return value == null || value.length() <= MAX_PROPS_STRING_LENGTH;
    }

    public static boolean isPropsArrayAllowed(int size) {
        return size <= MAX_PROPS_ARRAY_ITEMS;
    }

    /**
     * zip 条目路径校验：只允许扁平文件名或以「/」结尾的目录条目，
     * 拒绝绝对路径、反斜杠、冒号、控制字符、空段与「.」「..」遍历段。
     */
    public static boolean isValidZipEntryPath(String name) {
        if (name == null || name.isEmpty() || name.length() > MAX_ZIP_PATH_LENGTH) return false;
        if (name.startsWith("/") || name.contains("\\") || name.contains(":")) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (Character.isISOControl(c)) return false;
        }
        String path = name.endsWith("/") ? name.substring(0, name.length() - 1) : name;
        if (path.isEmpty()) return false;
        String[] segments = path.split("/", -1);
        if (segments.length > MAX_ZIP_PATH_SEGMENTS) return false;
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) return false;
        }
        return true;
    }

    /** 导出主题包建议文件名：仅保留安全字符，避免系统文件选择器拒绝或路径穿越。 */
    public static String exportFileName(String id, String version) {
        String safeId = sanitizeFilePart(id, FALLBACK_FILE_NAME);
        String safeVersion = sanitizeFilePart(version, FALLBACK_VERSION);
        if (safeVersion.startsWith("v") || safeVersion.startsWith("V")) {
            return "theme-" + safeId + "-" + safeVersion + ".sftheme";
        }
        return "theme-" + safeId + "-v" + safeVersion + ".sftheme";
    }

    private static String sanitizeFilePart(String raw, String fallback) {
        String cleaned = cleanText(raw);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < cleaned.length() && sb.length() < MAX_EXPORT_NAME_LENGTH; i++) {
            char c = cleaned.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') ||
                    (c >= '0' && c <= '9') || c == '.' || c == '_' || c == '-') {
                sb.append(c);
            }
        }
        String result = sb.toString().replaceAll("^\\.+", "");
        if (result.isEmpty() || ".".equals(result) || "..".equals(result)) return fallback;
        return result;
    }

    public static String exportDoneText(String name) {
        return "已导出「" + displayText(name, 16) + "」";
    }

    public static String exportFailedText(String reason) {
        String detail = cleanText(reason);
        return detail.isEmpty() ? "导出主题包失败" : "导出主题包失败：" + displayText(detail, MAX_DIALOG_TEXT_LENGTH);
    }

    public static String importFailedText(String reason) {
        String detail = cleanText(reason);
        return detail.isEmpty() ? "导入失败" : "导入失败：" + displayText(detail, MAX_DIALOG_TEXT_LENGTH);
    }

    /** 覆盖确认弹窗正文：旧版本、新版本与更新说明都做清洗与长度约束。 */
    public static String overwriteDialogText(String oldLabel, String newLabel, String updateNote) {
        String note = cleanText(updateNote);
        if (note.isEmpty()) note = "未提供更新说明";
        return "已存在 " + displayText(oldLabel, MAX_DIALOG_TEXT_LENGTH)
                + "，继续导入会替换为 " + displayText(newLabel, MAX_DIALOG_TEXT_LENGTH)
                + "。更新内容：" + displayText(note, MAX_DIALOG_TEXT_LENGTH);
    }

    /** 删除确认弹窗正文：清洗主题名，避免控制字符破坏排版。 */
    public static String deleteDialogText(String name) {
        return "确定删除「" + displayText(name, 16) + "」吗？删除后无法恢复；"
                + "若正在使用该主题会自动回退到默认内置主题。";
    }
}
