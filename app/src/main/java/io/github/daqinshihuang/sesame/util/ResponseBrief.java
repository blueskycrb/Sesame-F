package io.github.daqinshihuang.sesame.util;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 第三方响应体「摘要化 + 脱敏」工具（STEP 5.3）。
 *
 * <p>问题：MiniGameVendorReporter / GameCenterMiniGameReporter / TaskAlternative 里
 * 大量诊断日志直接把完整响应体（含 token / openid / cookie 等未知字段）写进运行日志，
 * 存在凭据泄漏面。运行日志默认会落盘并可分享，因此应默认只输出「结构摘要」或脱敏后的 brief。
 *
 * <p>提供三级强度，调用方按需要选择：
 * <ul>
 *   <li>{@link #summarize(String)}：最安全，只保留 JSON 字段名与值类型，零值泄漏；</li>
 *   <li>{@link #redact(String)}：对原始文本做敏感键值脱敏；</li>
 *   <li>{@link #brief(String, int)}：脱敏后截断，适合必须看少量值的场景。</li>
 * </ul>
 * 纯 JVM 实现，无 Android 依赖，可直接单测。
 */
public final class ResponseBrief {

    /** 敏感键名片段（大小写不敏感）：命中即脱敏其值。 */
    private static final Pattern SENSITIVE_KEY = Pattern.compile(
            "(?i)(token|open_?id|union_?id|cookie|authorization|secret|password|passwd|"
                    + "session|sign|signature|access_?key|app_?key|private_?key|credential|"
                    + "account|mobile|phone|id_?card|alipay_?user_?id|uid|user_?id)");

    /** JSON 形式的 "key":"value" / "key":123 */
    private static final Pattern JSON_KV = Pattern.compile(
            "(\"[^\"]+\"\\s*:\\s*)(\"(?:\\\\.|[^\"\\\\])*\"|[^,}\\s]+)");

    /** 表单/查询串形式的 key=value */
    private static final Pattern FORM_KV = Pattern.compile(
            "([A-Za-z0-9_.-]+)(=)([^&\\s,}]+)");

    /** 脱敏占位符 */
    private static final String MASK = "***";

    private ResponseBrief() {
    }

    /** 判断键名是否敏感。 */
    public static boolean isSensitiveKey(String key) {
        return key != null && SENSITIVE_KEY.matcher(key).find();
    }

    /**
     * 结构摘要：只保留 JSON 字段名与值类型（string/number/bool/null/object/array），
     * 完全不输出任何值，适合「想知道服务端返回了哪些字段、但绝不能泄漏内容」的诊断场景。
     */
    public static String summarize(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return "<empty>";
        }
        try {
            Object parsed = new org.json.JSONTokener(raw).nextValue();
            // 响应体应为 JSON 对象或数组；裸字符串/数字视为非 JSON 文本
            if (!(parsed instanceof JSONObject) && !(parsed instanceof JSONArray)) {
                return "<non-json len=" + raw.length() + ">";
            }
            return summarizeValue(parsed, 0);
        } catch (Throwable ignored) {
            return "<non-json len=" + raw.length() + ">";
        }
    }

    private static String summarizeValue(Object v, int depth) {
        if (depth > 5) {
            return "...";
        }
        if (v == null || v == JSONObject.NULL) {
            return "null";
        }
        if (v instanceof JSONObject) {
            JSONObject jo = (JSONObject) v;
            StringBuilder sb = new StringBuilder("{");
            java.util.Iterator<String> it = jo.keys();
            boolean first = true;
            while (it.hasNext()) {
                if (!first) {
                    sb.append(',');
                }
                first = false;
                String key = it.next();
                sb.append(key).append(':').append(summarizeValue(jo.opt(key), depth + 1));
            }
            return sb.append('}').toString();
        }
        if (v instanceof JSONArray) {
            JSONArray arr = (JSONArray) v;
            if (arr.length() == 0) {
                return "[]";
            }
            return "[" + summarizeValue(arr.opt(0), depth + 1)
                    + (arr.length() > 1 ? ",...×" + arr.length() : "") + "]";
        }
        if (v instanceof Boolean) {
            return "bool";
        }
        if (v instanceof Number) {
            return "num";
        }
        return "str";
    }

    /** 对原始文本中的敏感键值做脱敏，保留非敏感字段值。 */
    public static String redact(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        Matcher jsonM = JSON_KV.matcher(raw);
        StringBuffer sb = new StringBuffer();
        while (jsonM.find()) {
            String key = jsonM.group(1);
            String val = jsonM.group(2);
            String plainKey = key.replace("\"", "").replace(":", "").trim();
            String replacement = isSensitiveKey(plainKey)
                    ? key + MASK
                    : key + val;
            jsonM.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        jsonM.appendTail(sb);

        Matcher formM = FORM_KV.matcher(sb.toString());
        StringBuffer sb2 = new StringBuffer();
        while (formM.find()) {
            String key = formM.group(1);
            String val = formM.group(3);
            String replacement = isSensitiveKey(key)
                    ? key + formM.group(2) + MASK
                    : key + formM.group(2) + val;
            formM.appendReplacement(sb2, Matcher.quoteReplacement(replacement));
        }
        formM.appendTail(sb2);
        return sb2.toString();
    }

    /** 脱敏后截断到 maxLen（默认 240）。 */
    public static String brief(String raw) {
        return brief(raw, 240);
    }

    public static String brief(String raw, int maxLen) {
        String s = redact(raw);
        if (maxLen <= 0 || s.length() <= maxLen) {
            return s;
        }
        return s.substring(0, maxLen) + "…(len=" + raw.length() + ")";
    }
}
