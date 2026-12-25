package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.json.JSONObject;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 「AI答」结果策略：HTTP/异常分级、统一选项解析、百度搜索评分、日志脱敏截断。
 *
 * <p>现状问题（answerAI/ 模块）：
 * <ul>
 *   <li>{@link CustomAI} 自己维护 {@code RETRY_CODES} 与固定 800ms 重试，429 限流也按 800ms 重试，
 *       没有区分「限流 / 鉴权失败 / 网关临时故障 / 超时」；{@link TongyiAI} 与 {@link GeminiAI}
 *       则完全没有超时与重试，token 错误也会每题重试；</li>
 *   <li>三个提供商各自解析选项：{@link TongyiAI} 用 {@code Integer.parseInt(answerResult) - 1}
 *       （模型回 {@code "1\n"} 或「答案：1」直接失败），{@link GeminiAI} 用
 *       {@code answerResult.contains(answer)} 按列表顺序匹配（选项「是」会命中「不是」）；</li>
 *   <li>{@link BaiduAnswerSearch} 直接对整页 HTML 文本按选项原文做大小写敏感计数，
 *       题干自身也包含选项文本时会把题干算进去；页面出现「百度安全验证」时与「未命中」无法区分；</li>
 *   <li>{@code GeminiAI} 把 {@code key} 放在 URL query 里，日志只做裸截断，令牌可能进日志。</li>
 * </ul>
 *
 * <p>本类只做纯判定/纯解析，不读网络、不持有状态，无 Android / Xposed 依赖。
 */
public final class AnswerAIResultPolicy {

    private AnswerAIResultPolicy() {
    }

    /** 通道/单次请求结果分级。 */
    public enum Outcome {
        /** 成功拿到可用答案。 */
        SUCCESS,
        /** 服务端正常响应，但内容为空。 */
        EMPTY,
        /** 有响应但无法解析出选项下标（模型答非所问）。 */
        INVALID_INDEX,
        /** 429 限流：可重试，但退避应更长。 */
        RATE_LIMITED,
        /** 401/403 鉴权失败：重试无意义，应停用该通道并要求改配置。 */
        UNAUTHORIZED,
        /** 5xx 网关/服务端临时故障：可重试。 */
        SERVER_BUSY,
        /** 请求超时：可重试。 */
        TIMEOUT,
        /** 连接失败/IO 异常：可重试。 */
        NETWORK,
        /** 400/404 等请求本身不合法：重试无意义。 */
        BAD_REQUEST,
        /** 其他未知失败。 */
        UNKNOWN
    }

    /** 单通道默认最多尝试次数（首次 + 1 次重试）。 */
    public static final int DEFAULT_MAX_ATTEMPTS = 2;
    /** 普通瞬时故障重试基础间隔：800ms。 */
    public static final long RETRY_BASE_DELAY_MS = 800L;
    /** 普通瞬时故障重试间隔上限：8s。 */
    public static final long RETRY_MAX_DELAY_MS = 8_000L;
    /** 限流（429）重试基础间隔：2s。 */
    public static final long RATE_LIMIT_BASE_DELAY_MS = 2_000L;
    /** 限流（429）重试间隔上限：30s。 */
    public static final long RATE_LIMIT_MAX_DELAY_MS = 30_000L;

    /** 日志中响应体默认上限。 */
    public static final int DEFAULT_LOG_MAX_LENGTH = 500;

    private static final Pattern NUMBER_PATTERN = Pattern.compile("\\d+");
    private static final Pattern QUERY_SECRET_PATTERN = Pattern.compile(
            "(?i)([?&](?:key|api_key|apikey|token|access_token)=)([^&\\s\"']+)");
    private static final Pattern BEARER_PATTERN = Pattern.compile("(?i)(Bearer\\s+)[A-Za-z0-9._\\-]+");

    /**
     * HTTP 状态码分级：200-299 成功；408 超时；429 限流；401/403 鉴权失败；
     * 400/404/405/422 请求非法；5xx 服务端繁忙；其余未知。
     */
    public static Outcome classifyHttp(int statusCode) {
        if (statusCode >= 200 && statusCode < 300) {
            return Outcome.SUCCESS;
        }
        if (statusCode == 408) {
            return Outcome.TIMEOUT;
        }
        if (statusCode == 429) {
            return Outcome.RATE_LIMITED;
        }
        if (statusCode == 401 || statusCode == 403) {
            return Outcome.UNAUTHORIZED;
        }
        if (statusCode == 400 || statusCode == 404 || statusCode == 405 || statusCode == 422) {
            return Outcome.BAD_REQUEST;
        }
        if (statusCode >= 500 && statusCode < 600) {
            return Outcome.SERVER_BUSY;
        }
        return Outcome.UNKNOWN;
    }

    /** 异常分级：SocketTimeout/InterruptedIOException → TIMEOUT；其余 IOException → NETWORK。 */
    public static Outcome classifyError(Throwable t) {
        if (t == null) {
            return Outcome.UNKNOWN;
        }
        if (t instanceof SocketTimeoutException) {
            return Outcome.TIMEOUT;
        }
        if (t instanceof InterruptedIOException) {
            return Outcome.TIMEOUT;
        }
        String msg = t.getMessage();
        if (msg != null) {
            String lower = msg.toLowerCase(Locale.ROOT);
            if (lower.contains("timeout") || lower.contains("timed out")) {
                return Outcome.TIMEOUT;
            }
        }
        if (t instanceof IOException) {
            return Outcome.NETWORK;
        }
        return Outcome.UNKNOWN;
    }

    /** 是否可重试：限流 / 5xx / 超时 / 网络异常。鉴权失败与请求非法重试无意义。 */
    public static boolean isRetryable(Outcome outcome) {
        return outcome == Outcome.RATE_LIMITED || outcome == Outcome.SERVER_BUSY
                || outcome == Outcome.TIMEOUT || outcome == Outcome.NETWORK;
    }

    /** 是否应直接停用该通道（直到用户改配置）：鉴权失败、地址/模型参数非法。 */
    public static boolean shouldDisableProvider(Outcome outcome) {
        return outcome == Outcome.UNAUTHORIZED || outcome == Outcome.BAD_REQUEST;
    }

    /** 是否算一次通道失败（熔断计数口径：除 SUCCESS 外都算，含空响应与解析失败）。 */
    public static boolean isFailure(Outcome outcome) {
        return outcome == null || outcome != Outcome.SUCCESS;
    }

    /** 是否成功。 */
    public static boolean isSuccess(Outcome outcome) {
        return outcome == Outcome.SUCCESS;
    }

    /**
     * 第 attempt 次失败后的退避毫秒数（1 基）。普通故障 800 → 1600 → ... 封顶 8s；
     * 429 限流 2s → 4s → ... 封顶 30s。
     */
    public static long retryDelayMs(int attempt, Outcome outcome) {
        int n = Math.max(1, attempt);
        boolean rateLimited = outcome == Outcome.RATE_LIMITED;
        long base = rateLimited ? RATE_LIMIT_BASE_DELAY_MS : RETRY_BASE_DELAY_MS;
        long max = rateLimited ? RATE_LIMIT_MAX_DELAY_MS : RETRY_MAX_DELAY_MS;
        long delay = base;
        for (int i = 1; i < n && delay < max; i++) {
            delay *= 2L;
        }
        return Math.min(delay, max);
    }

    // ---------------------------------------------------------------------
    // 统一选项解析（CustomAI / TongyiAI / GeminiAI 共用）
    // ---------------------------------------------------------------------

    /**
     * 从模型回复里解析 0 基选项下标；无法确定时返回 null。
     *
     * <p>依次尝试：① 每个 JSON 对象的数字值（1 基）→ ② JSON 文本值（精确/字母/唯一包含匹配）
     * → ③ 整段文本精确匹配 → ④ 整段文本的字母序号（A/B/C...）→ ⑤ 整段文本唯一包含匹配
     * → ⑥ 整段文本里最后一个合法数字。多个 JSON 时取最后一个能给出有效下标的。
     */
    public static Integer parseChoiceIndex(String answer, List<String> options) {
        if (answer == null || options == null || options.isEmpty()) {
            return null;
        }
        String text = answer.trim();
        if (text.isEmpty()) {
            return null;
        }
        int size = options.size();

        Integer jsonIndex = null;
        for (JSONObject json : extractJsonObjects(text)) {
            Integer index = parseJsonNumbers(json, size);
            if (index == null) {
                index = parseJsonTexts(json, options);
            }
            if (index != null) {
                jsonIndex = index;
            }
        }
        if (jsonIndex != null) {
            return jsonIndex;
        }

        Integer index = matchExact(text, options);
        if (index != null) {
            return index;
        }
        index = matchChoiceLetter(text, size);
        if (index != null) {
            return index;
        }
        index = matchUniqueContains(text, options);
        if (index != null) {
            return index;
        }
        return matchLastNumber(text, size);
    }

    private static Integer matchLastNumber(String text, int size) {
        Matcher matcher = NUMBER_PATTERN.matcher(text);
        Integer result = null;
        while (matcher.find()) {
            Integer index = toIndexByText(matcher.group(), size);
            if (index != null) {
                result = index;
            }
        }
        return result;
    }

    private static Integer parseJsonNumbers(JSONObject json, int size) {
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            Object value = json.opt(keys.next());
            if (value instanceof Number) {
                Integer index = toIndex(((Number) value).intValue(), size);
                if (index != null) {
                    return index;
                }
            } else if (value instanceof String) {
                Integer index = toIndexByText(((String) value).trim(), size);
                if (index != null) {
                    return index;
                }
            }
        }
        return null;
    }

    private static Integer parseJsonTexts(JSONObject json, List<String> options) {
        Iterator<String> keys = json.keys();
        while (keys.hasNext()) {
            Object value = json.opt(keys.next());
            if (!(value instanceof String)) {
                continue;
            }
            String s = (String) value;
            Integer index = matchExact(s, options);
            if (index == null) {
                index = matchChoiceLetter(s, options.size());
            }
            if (index == null) {
                index = matchUniqueContains(s, options);
            }
            if (index != null) {
                return index;
            }
        }
        return null;
    }

    /** 1 基数字转 0 基下标，越界返回 null。 */
    private static Integer toIndex(int number, int size) {
        int index = number - 1;
        return (index >= 0 && index < size) ? index : null;
    }

    /** 纯数字字符串序号（1 基），非纯数字或越界返回 null。 */
    private static Integer toIndexByText(String text, int size) {
        if (text == null || text.isEmpty() || !NUMBER_PATTERN.matcher(text).matches()) {
            return null;
        }
        try {
            return toIndex(Integer.parseInt(text), size);
        } catch (Exception e) {
            return null;
        }
    }

    /** 与选项做归一化精确比对（去标点空白、全角转半角、小写）。 */
    private static Integer matchExact(String value, List<String> options) {
        String target = AnswerAICache.normalize(value);
        if (target.isEmpty()) {
            return null;
        }
        for (int i = 0, size = options.size(); i < size; i++) {
            if (target.equals(AnswerAICache.normalize(options.get(i)))) {
                return i;
            }
        }
        return null;
    }

    /**
     * 唯一包含匹配：文本包含某选项或被某选项包含；同时命中多个选项判为不确定返回 null，
     * 避免「北京」与「北京市」这类子串关系选错。
     */
    private static Integer matchUniqueContains(String value, List<String> options) {
        String target = AnswerAICache.normalize(value);
        if (target.isEmpty()) {
            return null;
        }
        Integer hit = null;
        for (int i = 0, size = options.size(); i < size; i++) {
            String option = AnswerAICache.normalize(options.get(i));
            if (option.isEmpty()) {
                continue;
            }
            if (target.contains(option) || option.contains(target)) {
                if (hit != null) {
                    return null;
                }
                hit = i;
            }
        }
        return hit;
    }

    /**
     * 字母序号：允许「A」「选B」「答案：C。」这类写法，仅识别 A-H 且必须在选项数内。
     * 先剥掉常见前缀与标点，归一化后若只剩单个字母才生效，避免英文选项文本误判。
     */
    private static Integer matchChoiceLetter(String value, int size) {
        if (value == null) {
            return null;
        }
        String s = value.trim();
        s = s.replaceAll("(?i)^(答案是|答案为|答案|选项是|选项|应选|应该选|请选择|请选|选择|选)\\s*[:：]?\\s*", "");
        s = s.replaceAll("[\\s。.！!？?、,，;；\"'“”()（）]", "");
        s = s.toUpperCase(Locale.ROOT);
        if (s.length() != 1) {
            return null;
        }
        char c = s.charAt(0);
        if (c < 'A' || c > 'H') {
            return null;
        }
        return toIndex(c - 'A' + 1, size);
    }

    /** 提取文本里所有能解析成功的 JSON 对象（支持裸 JSON、```json 围栏、多个示例+答案）。 */
    static List<JSONObject> extractJsonObjects(String text) {
        List<JSONObject> result = new ArrayList<>();
        int searchFrom = 0;
        while (searchFrom < text.length()) {
            int start = text.indexOf('{', searchFrom);
            if (start < 0) {
                break;
            }
            int end = findObjectEnd(text, start);
            if (end > start) {
                JSONObject json = parseJsonOrNull(text.substring(start, end + 1));
                if (json != null) {
                    result.add(json);
                }
            }
            searchFrom = start + 1;
        }
        return result;
    }

    /** 从 start 处的 '{' 向右找配对的 '}'，跳过字符串字面量里的括号；找不到返回 -1。 */
    private static int findObjectEnd(String text, int start) {
        int depth = 0;
        boolean inString = false;
        boolean escaped = false;
        for (int i = start, len = text.length(); i < len; i++) {
            char c = text.charAt(i);
            if (inString) {
                if (escaped) {
                    escaped = false;
                } else if (c == '\\') {
                    escaped = true;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}' && --depth == 0) {
                return i;
            }
        }
        return -1;
    }

    private static JSONObject parseJsonOrNull(String text) {
        try {
            return new JSONObject(text);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // ---------------------------------------------------------------------
    // 百度搜索结果评分
    // ---------------------------------------------------------------------

    /**
     * 增强版搜索评分：归一化后统计选项出现次数，先剔除题干文本（题干常包含全部选项），
     * 再处理选项互为子串的情况（「北京」与「北京市」同时命中时扣除长者次数）。
     * 并列时取页面中首次出现位置更靠前的选项。
     *
     * @return 命中的原始选项文本；未命中返回空串
     */
    public static String pickSearchAnswer(String pageText, String question, List<String> options) {
        if (pageText == null || pageText.isEmpty() || options == null || options.isEmpty()) {
            return "";
        }
        String page = AnswerAICache.normalize(pageText);
        if (page.isEmpty()) {
            return "";
        }
        String q = AnswerAICache.normalize(question);
        if (q.length() >= 4) {
            page = page.replace(q, "");
        }
        int size = options.size();
        String[] norms = new String[size];
        int[] counts = new int[size];
        int[] positions = new int[size];
        for (int i = 0; i < size; i++) {
            norms[i] = AnswerAICache.normalize(options.get(i));
            counts[i] = norms[i].isEmpty() ? 0 : countOccurrences(page, norms[i]);
            positions[i] = norms[i].isEmpty() ? -1 : page.indexOf(norms[i]);
        }
        // 子串扣减：长者出现时必然带着短者，短者独立出现次数要扣掉
        int[] adjusted = counts.clone();
        for (int i = 0; i < size; i++) {
            if (norms[i].isEmpty()) {
                continue;
            }
            for (int j = 0; j < size; j++) {
                if (i == j || norms[j].length() <= norms[i].length()
                        || !norms[j].contains(norms[i])) {
                    continue;
                }
                adjusted[i] = Math.max(0, adjusted[i] - counts[j]);
            }
        }
        int best = -1;
        for (int i = 0; i < size; i++) {
            if (adjusted[i] <= 0) {
                continue;
            }
            if (best < 0 || adjusted[i] > adjusted[best]
                    || (adjusted[i] == adjusted[best] && positions[i] >= 0
                    && (positions[best] < 0 || positions[i] < positions[best]))) {
                best = i;
            }
        }
        return best < 0 ? "" : options.get(best);
    }

    /** 页面是否被百度风控/验证码拦截（此时返回空是“被拦”，不是“未命中”）。 */
    public static boolean isBlockedPage(String html) {
        if (html == null || html.isEmpty()) {
            return false;
        }
        String lower = html.toLowerCase(Locale.ROOT);
        return html.contains("百度安全验证") || html.contains("安全验证")
                || html.contains("请输入验证码") || html.contains("请完成验证")
                || lower.contains("wappass.baidu.com") || lower.contains("captcha");
    }

    private static int countOccurrences(String text, String sub) {
        if (text == null || sub == null || sub.isEmpty()) {
            return 0;
        }
        int count = 0;
        int from = 0;
        while (true) {
            int idx = text.indexOf(sub, from);
            if (idx < 0) {
                break;
            }
            count++;
            from = idx + sub.length();
            if (count > 1000) {
                break;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------------
    // 日志脱敏
    // ---------------------------------------------------------------------

    /** 日志脱敏 + 截断：抹掉明文令牌、query 里的 key/token 参数与 Bearer 头，再按上限截断。 */
    public static String safeLog(String text, String secret, int maxLength) {
        if (text == null) {
            return "";
        }
        String result = text;
        if (secret != null && !secret.isEmpty()) {
            result = result.replace(secret, "***");
        }
        result = QUERY_SECRET_PATTERN.matcher(result).replaceAll("$1***");
        result = BEARER_PATTERN.matcher(result).replaceAll("$1***");
        int max = maxLength > 0 ? maxLength : DEFAULT_LOG_MAX_LENGTH;
        if (result.length() > max) {
            result = result.substring(0, max) + "...";
        }
        return result;
    }
}
