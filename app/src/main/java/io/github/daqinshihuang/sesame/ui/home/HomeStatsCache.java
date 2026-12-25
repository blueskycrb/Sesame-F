package io.github.daqinshihuang.sesame.ui.home;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 「首页」统计快照缓存：按 uid 缓存已解析的 {@code statistics.json}，
 * 以「文件 mtime + 文件长度 + 北京业务日」三元组判定是否仍可复用。
 *
 * <p>现状问题（{@code Statistics.readFrom} / 首页刷新）：
 * <ul>
 *   <li>首页每次回到前台、每次点「首页」tab 都会对每个账号重新读盘并 Jackson 解析，
 *       文件没变也照样解析；账号多时全部发生在主线程；</li>
 *   <li>「今日」数据依赖业务日：同一份文件在跨天后必须重新应用 {@code updateDayOf} 归零，
 *       只按 mtime 缓存会把昨天的「今日」一直留在内存里；</li>
 *   <li>缓存对象可能被调用方取出后修改（{@code updateDayOf}），必须存副本 / 返回副本。</li>
 * </ul>
 *
 * <p>纯逻辑，无 Android / Xposed 依赖，所有方法线程安全；容量按 LRU 淘汰，避免账号目录无限增长。
 */
public final class HomeStatsCache {

    /** 默认容量：足够覆盖常见多账号（含切号历史），又不会把整机账号统计长期留在内存。 */
    public static final int DEFAULT_CAPACITY = 32;

    private static final class Entry {
        final long modified;
        final long length;
        final String dayKey;
        final Object value;

        Entry(long modified, long length, String dayKey, Object value) {
            this.modified = modified;
            this.length = length;
            this.dayKey = dayKey;
            this.value = value;
        }

        boolean matches(long modified, long length, String dayKey) {
            return this.modified == modified && this.length == length
                    && this.dayKey != null && this.dayKey.equals(dayKey);
        }
    }

    /** accessOrder=true：get 也刷新顺序，实现 LRU 淘汰。 */
    private static final LinkedHashMap<String, Entry> CACHE =
            new LinkedHashMap<>(16, 0.75f, true);

    private static int capacity = DEFAULT_CAPACITY;
    private static long hits;
    private static long misses;

    private HomeStatsCache() {
    }

    private static String norm(String key) {
        return key == null ? "" : key.trim();
    }

    /**
     * 取缓存：只有 mtime / length / dayKey 全部一致才算命中；
     * 任一不一致按未命中计（调用方重新解析后 {@link #put} 覆盖；不在此处驱逐，
     * 避免旧时间戳查询误删刚写入的新条目，容量由 LRU 约束）。
     */
    @SuppressWarnings("unchecked")
    public static synchronized <T> T get(String key, long modified, long length, String dayKey) {
        String k = norm(key);
        Entry entry = CACHE.get(k);
        if (entry != null && entry.matches(modified, length, dayKey) && entry.value != null) {
            hits++;
            return (T) entry.value;
        }
        misses++;
        return null;
    }

    /** 写入缓存（null 值忽略）；超出容量时淘汰最久未使用条目。 */
    public static synchronized <T> void put(String key, long modified, long length,
                                            String dayKey, T value) {
        if (value == null) {
            return;
        }
        String k = norm(key);
        CACHE.put(k, new Entry(modified, length, dayKey == null ? "" : dayKey, value));
        trimToCapacity();
    }

    /** 某个账号的统计文件被写过后主动失效（写方可调用；不调用也会因 mtime 变化自动失效）。 */
    public static synchronized void invalidate(String key) {
        CACHE.remove(norm(key));
    }

    /** 清空全部条目并清零命中/未命中计数。 */
    public static synchronized void clear() {
        CACHE.clear();
        hits = 0L;
        misses = 0L;
    }

    public static synchronized int size() {
        return CACHE.size();
    }

    public static synchronized long hits() {
        return hits;
    }

    public static synchronized long misses() {
        return misses;
    }

    /** 调整容量（测试或按账号数扩展）；小于 1 按 1 处理，并立即按新容量淘汰。 */
    public static synchronized void setCapacity(int max) {
        capacity = Math.max(1, max);
        trimToCapacity();
    }

    private static void trimToCapacity() {
        Iterator<Map.Entry<String, Entry>> it = CACHE.entrySet().iterator();
        while (CACHE.size() > capacity && it.hasNext()) {
            it.next();
            it.remove();
        }
    }
}
