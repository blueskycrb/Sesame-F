package io.github.daqinshihuang.sesame.util.log;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 日志出口统一脱敏。
 *
 * <p>在基线 {@code Log.maskSensitive} 的基础上：
 * <ul>
 *   <li>保留手机号 / 邮箱 / JSON 凭据字段的既有输出格式；</li>
 *   <li>补齐非 JSON 形态：{@code token=xxx}、{@code password=xxx}、{@code Authorization: Bearer xxx}、
 *       {@code Cookie: a=b}，避免日志被分享/导出时把查询串和请求头里的凭据带出去；</li>
 *   <li>手机号改为单遍手写扫描（原正则对每条含数字 1 的日志都要跑一遍，时间戳就会触发），
 *       只在确实存在 11 位手机号时创建新串；</li>
 *   <li>超过 {@link #MAX_MASK_LENGTH} 字节的日志保持原样跳过（完整 RPC 响应），避免回溯开销。</li>
 * </ul>
 *
 * <p>纯逻辑、无 Android 依赖、线程安全（Pattern 不可变）。{@link #mask(String)} 幂等。
 */
public final class LogRedactor {

    /** 超过该长度跳过脱敏：完整 RPC 响应等超长串本身不含可脱敏语义，只徒增开销。 */
    public static final int MAX_MASK_LENGTH = 2048;

    /** 邮箱：仅保留首字符与域名 → a***@example.com。 */
    private static final Pattern EMAIL = Pattern.compile(
            "([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})");

    /** JSON 凭据字段：键名精确匹配、值 ≥4 字符，线性扫描无回溯。 */
    private static final Pattern JSON_CREDENTIAL = Pattern.compile(
            "(\"(?:token|accessToken|access_token|ssoToken|sessionId|session_id|authCode|auth_code|openid|openId"
                    + "|alispCode|alisp_code|refreshToken|refresh_token|idToken|id_token|jsCode|js_code|secret|password)\""
                    + "\\s*:\\s*\")([^\"]{4,})(\")");

    /** Authorization 请求头 / 参数：整段凭据打码。 */
    private static final Pattern AUTH_HEADER = Pattern.compile(
            "(?i)(\\bauthorization\\s*[:=]\\s*)(?:(?:Bearer|Basic)\\s+)?[^\\r\\n,;\\s]+");

    /** Cookie 请求头：整行值打码。 */
    private static final Pattern COOKIE_HEADER = Pattern.compile(
            "(?i)(\\b(?:set-)?cookie\\s*[:=]\\s*)[^\\r\\n]+");

    /** 裸露的 Bearer token（不跟 Authorization 键名时）。 */
    private static final Pattern BEARER = Pattern.compile(
            "(?i)(\\bBearer\\s+)[A-Za-z0-9._~+/=-]{4,}");

    /** key=value / key: value 形态的凭据字段；保留键名与分隔符，只打码值。 */
    private static final Pattern KEY_VALUE = Pattern.compile(
            "(?i)(?<![\\w$])((?:access_?token|refresh_?token|id_?token|sso_?token|token|session_?id|sessionid"
                    + "|auth_?code|open_?id|openid|alisp_?code|js_?code|secret|password|passwd|pwd)\\s*[:=]\\s*)"
                    + "(?:\"[^\"]*\"|'[^']*'|[^\\s,&;}\\]]+)");

    private LogRedactor() {
    }

    /**
     * 对日志正文做脱敏；无命中时返回原串（不额外分配）。
     */
    public static String mask(String msg) {
        if (msg == null || msg.isEmpty() || msg.length() > MAX_MASK_LENGTH) {
            return msg;
        }
        String out = msg;
        if (out.indexOf('@') >= 0) {
            out = EMAIL.matcher(out).replaceAll("$1***@$2");
        }
        out = maskPhones(out);
        if (out.indexOf('"') >= 0) {
            out = JSON_CREDENTIAL.matcher(out).replaceAll("$1***$3");
        }
        if (out.indexOf('=') >= 0 || out.indexOf(':') >= 0) {
            out = AUTH_HEADER.matcher(out).replaceAll("$1***");
            out = COOKIE_HEADER.matcher(out).replaceAll("$1***");
            out = KEY_VALUE.matcher(out).replaceAll("$1***");
        }
        if (containsIgnoreCase(out, "bearer")) {
            out = BEARER.matcher(out).replaceAll("$1***");
        }
        return out;
    }

    /**
     * 手写手机号脱敏：11 位连续数字、首位 1、第二位 3-9，且前后不紧邻数字。
     * <p>保留前 3 后 4，中间 4 位替换为 {@code ****}；与基线正则
     * {@code (?<!\d)(1[3-9]\d)(\d{4})(\d{4})(?!\d)} 等价，但不需要每条日志跑一次正则。
     */
    static String maskPhones(String s) {
        StringBuilder sb = null;
        int n = s.length();
        int copied = 0;
        int i = 0;
        while (i < n) {
            if (!isAsciiDigit(s.charAt(i))) {
                i++;
                continue;
            }
            int start = i;
            while (i < n && isAsciiDigit(s.charAt(i))) {
                i++;
            }
            // 仅整段刚好 11 位数字才匹配（前后由非数字边界天然保证）
            if (i - start == 11) {
                char first = s.charAt(start);
                char second = s.charAt(start + 1);
                if (first == '1' && second >= '3' && second <= '9') {
                    if (sb == null) {
                        sb = new StringBuilder(n + 4);
                    }
                    sb.append(s, copied, start);
                    sb.append(s, start, start + 3);
                    sb.append("****");
                    // 后 4 位（start+7..i）留到下一次 append 原样带出
                    copied = start + 7;
                }
            }
        }
        if (sb == null) {
            return s;
        }
        sb.append(s, copied, n);
        return sb.toString();
    }

    /** 大小写不敏感包含判断：不创建小写副本，用于决定是否值得跑 Bearer 正则。 */
    private static boolean containsIgnoreCase(String s, String lowerNeedle) {
        int limit = s.length() - lowerNeedle.length();
        for (int i = 0; i <= limit; i++) {
            if (s.regionMatches(true, i, lowerNeedle, 0, lowerNeedle.length())) {
                return true;
            }
        }
        return false;
    }

    /** 两字符比较：不引入额外正则，也避免逐字符 Character 装箱。 */
    private static boolean isAsciiDigit(char c) {
        return c >= '0' && c <= '9';
    }
}
