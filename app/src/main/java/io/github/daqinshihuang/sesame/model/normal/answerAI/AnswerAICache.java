package io.github.daqinshihuang.sesame.model.normal.answerAI;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 「AI答」题目 → 答案的轮内/跨轮缓存（LRU + TTL）。
 *
 * <p>现状问题（answerAI/ 模块）：
 * <ul>
 *   <li>{@link AnswerAI#getAnswer(String, List)} 每题都重新走 AI / 百度：同一题目在
 *       答题重试、切账号、同时跑多个答题任务（新村/庄园/海洋/运动）时会被重复请求，
 *       每次都消耗一次 AI token 与一次百度搜索，且 AI 失败时每题还要等满超时；</li>
 *   <li>百度的搜索结果、AI 的 prompt 与响应都没有任何本地记忆；</li>
 *   <li>缓存 key 必须同时包含题干与选项：同一题干换一组选项（活动换题）不能命中旧答案。</li>
 * </ul>
 *
 * <p>缓存 key 由「题干归一化 + 选项列表归一化」拼成，归一化会做全角转半角、去空白与标点、
 * 统一小写，因此模型/接口返回的换行、全角符号差异不会造成重复请求。
 * 只缓存「确实是当前选项之一」的非空答案；TTL 默认 6 小时，容量默认 256 条，
 * 超容量按 LRU 淘汰。纯逻辑，无 Android / Xposed 依赖，线程安全。
 */
public final class AnswerAICache {

    /** 默认缓存有效期：6 小时（跨一个答题时段足够，又不会把隔天旧题答案带出来）。 */
    public static final long DEFAULT_TTL_MS = 6L * 60L * 60L * 1000L;
    /** 默认容量：256 条（每题一行选项，体积可忽略）。 */
    public static final int DEFAULT_MAX_ENTRIES = 256;

    private static final String KEY_SEP = "\u0001";
    private static final String OPTION_SEP = "\u0002";

    private static final class Entry {
        final String answer;
        final long expiresAt;

        Entry(String answer, long expiresAt) {
            this.answer = answer;
            this.expiresAt = expiresAt;
        }
    }

    private final LinkedHashMap<String, Entry> entries =
            new LinkedHashMap<>(32, 0.75f, true);
    private final long ttlMs;
    private final int maxEntries;

    private long hits;
    private long misses;
    private long puts;
    private long evictions;

    public AnswerAICache() {
        this(DEFAULT_TTL_MS, DEFAULT_MAX_ENTRIES);
    }

    public AnswerAICache(long ttlMs, int maxEntries) {
        this.ttlMs = Math.max(1L, ttlMs);
        this.maxEntries = Math.max(1, maxEntries);
    }

    /**
     * 归一化题干与选项并拼成缓存 key。
     * 选项顺序敏感（同一题干选项顺序不同视为不同题）。
     */
    public static String key(String question, List<String> options) {
        StringBuilder sb = new StringBuilder();
        sb.append(normalize(question));
        sb.append(KEY_SEP);
        if (options != null) {
            for (String option : options) {
                sb.append(normalize(option)).append(OPTION_SEP);
            }
        }
        return sb.toString();
    }

    /** 命中返回答案；过期或不存在返回 null（过期项顺手移除，并计入 miss）。 */
    public synchronized String get(String question, List<String> options, long nowMillis) {
        String k = key(question, options);
        Entry e = entries.get(k);
        if (e == null) {
            misses++;
            return null;
        }
        if (AnswerAIClock.isExpired(e.expiresAt, nowMillis)) {
            entries.remove(k);
            misses++;
            return null;
        }
        hits++;
        return e.answer;
    }

    /**
     * 写入缓存。空答案或答案不在当前选项内时不写，返回 false；
     * 成功写入返回 true。重复写同 key 会覆盖并刷新 TTL。
     */
    public synchronized boolean put(String question, List<String> options, String answer, long nowMillis) {
        if (answer == null || answer.trim().isEmpty()) {
            return false;
        }
        if (options == null || !options.contains(answer)) {
            return false;
        }
        String k = key(question, options);
        entries.remove(k);
        entries.put(k, new Entry(answer, AnswerAIClock.expiresAt(nowMillis, ttlMs)));
        puts++;
        while (entries.size() > maxEntries) {
            Iterator<Map.Entry<String, Entry>> it = entries.entrySet().iterator();
            if (!it.hasNext()) {
                break;
            }
            it.next();
            it.remove();
            evictions++;
        }
        return true;
    }

    /** 按题干 + 选项删除一条缓存（换题/纠错时使用）。 */
    public synchronized void invalidate(String question, List<String> options) {
        entries.remove(key(question, options));
    }

    /** 清空全部缓存（切号/重新配置 AI 时使用）。 */
    public synchronized void clear() {
        entries.clear();
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized long hits() {
        return hits;
    }

    public synchronized long misses() {
        return misses;
    }

    public synchronized long puts() {
        return puts;
    }

    public synchronized long evictions() {
        return evictions;
    }

    /**
     * 归一化：全角字母/数字转半角、只保留字母/数字/CJK 字符、统一小写。
     * 题干与选项的空白、标点、全半角差异在比较前都会被消除。
     */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(text.length());
        for (int i = 0, len = text.length(); i < len; i++) {
            char c = text.charAt(i);
            if (c >= 'Ａ' && c <= 'Ｚ') {
                c -= 0xFEE0;
            } else if (c >= 'ａ' && c <= 'ｚ') {
                c -= 0xFEE0;
            } else if (c >= '０' && c <= '９') {
                c -= 0xFEE0;
            } else if (c == '\u3000') {
                c = ' ';
            }
            if (Character.isLetterOrDigit(c)) {
                sb.append(Character.toLowerCase(c));
            }
        }
        return sb.toString();
    }

    /** 小写 key 的稳定摘要（仅用于日志/排查，不参与缓存查找）。 */
    static String shortKey(String question, List<String> options) {
        String k = key(question, options);
        return String.format(Locale.ROOT, "%08x", k.hashCode());
    }
}
