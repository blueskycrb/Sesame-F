package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 使用说明页与扩展功能页的提示文案、输入校验策略。
 *
 * <p>使用说明页基线在 {@code AndroidView} 工厂里同步读取 72 KB 的 {@code assets/使用说明.md}
 * 并解析成 JSON、拼出整页 HTML，全部压在组合期的 UI 线程上；回退文档与加载态文案也直接写死在页面里。
 * 扩展页则允许把空路径 ID 直接发给宿主，清空队列没有二次确认，提示文案散落在点按回调中。
 * 这里把上述文案与「路径 ID 是否可发送」的判定收口成纯逻辑，便于单测与复用。
 */
public final class GuideExtensionPolicy {

    /** 使用说明资产读取 / 解析期间显示的占位提示。 */
    public static final String LOADING_TEXT = "正在加载使用说明…";
    /** 资产缺失或读取失败时的内置回退文档（沿用基线行为，不再散落在页面里）。 */
    public static final String FALLBACK_MARKDOWN =
            "一、使用说明\n（一）加载失败\n1. 原因\n（1）未找到使用说明文件，请确认安装包完整。";
    /** 路径 ID 为空时的提示。 */
    public static final String EMPTY_PATH_TEXT = "请输入路径ID";
    /** 未知扩展请求类型的前缀。 */
    public static final String UNKNOWN_REQUEST_PREFIX = "未知的扩展请求：";
    /** 清空走路路径队列的确认弹窗标题。 */
    public static final String CLEAR_QUEUE_TITLE = "清空自定义走路路径";
    /** 清空走路路径队列的确认弹窗正文。 */
    public static final String CLEAR_QUEUE_TEXT = "确认清空队列中的全部自定义走路路径？";
    /** 清空请求发送后的提示。 */
    public static final String CLEAR_QUEUE_SENT_TEXT = "已发送清空队列请求";
    /** 添加路径请求发送后的提示前缀。 */
    public static final String PATH_SENT_PREFIX = "已发送路径ID：";

    private GuideExtensionPolicy() {
    }

    /** 使用说明加载中的占位文案。 */
    public static String loadingText() {
        return LOADING_TEXT;
    }

    /** 使用说明资产读取失败时的回退 Markdown。 */
    public static String fallbackMarkdown() {
        return FALLBACK_MARKDOWN;
    }

    /**
     * 校验待添加的走路路径 ID。
     *
     * @param input 输入框原始内容，可为 null
     * @return 可发送时返回 {@code null}；否则返回应显示给用户的提示
     */
    public static String validateWalkPathId(String input) {
        return normalize(input).isEmpty() ? EMPTY_PATH_TEXT : null;
    }

    /** 去掉首尾空白（含全角空格等 Unicode 空白）；null 视为空串。 */
    public static String normalize(String input) {
        if (input == null) {
            return "";
        }
        int start = 0;
        int end = input.length();
        while (start < end && isBlank(input.charAt(start))) {
            start++;
        }
        while (end > start && isBlank(input.charAt(end - 1))) {
            end--;
        }
        return input.substring(start, end);
    }

    /** 输入是否可以被发送：非空（去空白后）。 */
    public static boolean isWalkPathIdValid(String input) {
        return validateWalkPathId(input) == null;
    }

    /** 未知扩展请求类型的提示。 */
    public static String unknownRequestText(String type) {
        return UNKNOWN_REQUEST_PREFIX + (type == null ? "" : type);
    }

    /** 清空队列确认弹窗标题。 */
    public static String clearQueueTitle() {
        return CLEAR_QUEUE_TITLE;
    }

    /** 清空队列确认弹窗正文。 */
    public static String clearQueueText() {
        return CLEAR_QUEUE_TEXT;
    }

    /** 清空队列请求已发送的提示。 */
    public static String clearQueueSentText() {
        return CLEAR_QUEUE_SENT_TEXT;
    }

    /** 路径 ID 已发送的提示；ID 先做去空白处理。 */
    public static String pathSentText(String id) {
        return PATH_SENT_PREFIX + normalize(id);
    }

    private static boolean isBlank(char c) {
        return Character.isWhitespace(c) || Character.isSpaceChar(c);
    }
}
