package io.github.daqinshihuang.sesame.ui.settings;

import java.io.IOException;
import java.io.Reader;

/**
 * 设置页「导入配置」的预检与限长读取。
 *
 * <p>基线在结果回调（主线程）里无上限 {@code readText()} 整份配置，再用 Jackson 解析整棵树只为判断
 * 顶层是否有 {@code modelFieldsMap}；误选几十 MB 文件时会直接卡住甚至 OOM。这里先流式限长读取，
 * 再做一遍纯文本顶层键扫描（处理字符串与转义、只认顶层成员），失败快速返回；
 * 通过后仍由调用方用 Jackson 做完整语法校验并写盘，后台线程执行。
 */
public final class SettingImportPolicy {

    /** 单份配置文本字符上限：8M 字符（UTF-16 约 16MB 内存），足够覆盖包含全部模型字段的配置。 */
    public static final int DEFAULT_MAX_CHARS = 8 * 1024 * 1024;

    public enum Status {
        OK,
        EMPTY,
        TOO_LARGE,
        NOT_OBJECT,
        MISSING_FIELDS_MAP
    }

    /** 流式读取超过上限时抛出，调用方按「导入失败」处理而不是把文件读进内存。 */
    public static final class TooLargeException extends IOException {
        public TooLargeException(int maxChars) {
            super("config text exceeds " + maxChars + " chars");
        }
    }

    private SettingImportPolicy() {
    }

    /** 以默认上限做快速结构检查。 */
    public static Status check(String text) {
        return check(text, DEFAULT_MAX_CHARS);
    }

    /**
     * 快速检查：大小 → 是否为空 → 是否顶层 JSON 对象 → 顶层是否含 modelFieldsMap 成员。
     * 不校验完整 JSON 语法（交给后续 Jackson），但会正确跳过字符串内的花括号与转义引号。
     */
    public static Status check(CharSequence text, int maxChars) {
        if (text == null) return Status.EMPTY;
        if (maxChars > 0 && text.length() > maxChars) return Status.TOO_LARGE;
        int n = text.length();
        int start = skipWs(text, 0, n);
        if (start >= n) return Status.EMPTY;
        if (text.charAt(start) != '{') return Status.NOT_OBJECT;
        int depth = 0;
        boolean expectKey = false;
        boolean found = false;
        int i = start;
        while (i < n) {
            char c = text.charAt(i);
            if (c == '"') {
                int end = findStringEnd(text, i + 1, n);
                if (end < 0) break;
                if (depth == 1 && expectKey) {
                    int after = skipWs(text, end + 1, n);
                    if (after < n && text.charAt(after) == ':') {
                        if (regionEquals(text, i + 1, end, "modelFieldsMap")) found = true;
                        expectKey = false;
                        i = after + 1;
                        continue;
                    }
                }
                i = end + 1;
                continue;
            }
            if (c == '{' || c == '[') {
                depth++;
                if (c == '{' && depth == 1) expectKey = true;
            } else if (c == '}' || c == ']') {
                depth--;
                if (depth <= 0) break;
            } else if (c == ',' && depth == 1) {
                expectKey = true;
            }
            i++;
        }
        return found ? Status.OK : Status.MISSING_FIELDS_MAP;
    }

    /** 从 Reader 读取至多 maxChars 个字符；超过即抛 TooLargeException，避免整份超大文件进内存。 */
    public static String readLimited(Reader reader, int maxChars) throws IOException {
        if (reader == null) return "";
        if (maxChars <= 0) maxChars = DEFAULT_MAX_CHARS;
        StringBuilder out = new StringBuilder(Math.min(maxChars, 8192));
        char[] buffer = new char[8192];
        int read;
        while ((read = reader.read(buffer)) != -1) {
            if (out.length() + read > maxChars) throw new TooLargeException(maxChars);
            out.append(buffer, 0, read);
        }
        return out.toString();
    }

    private static int skipWs(CharSequence text, int i, int n) {
        while (i < n) {
            char c = text.charAt(i);
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == '\uFEFF' || c == '\u3000') {
                i++;
            } else {
                break;
            }
        }
        return i;
    }

    private static int findStringEnd(CharSequence text, int start, int n) {
        boolean escape = false;
        for (int i = start; i < n; i++) {
            char c = text.charAt(i);
            if (escape) {
                escape = false;
            } else if (c == '\\') {
                escape = true;
            } else if (c == '"') {
                return i;
            }
        }
        return -1;
    }

    private static boolean regionEquals(CharSequence text, int from, int to, String expected) {
        if (to - from != expected.length()) return false;
        for (int i = 0; i < expected.length(); i++) {
            if (text.charAt(from + i) != expected.charAt(i)) return false;
        }
        return true;
    }
}
