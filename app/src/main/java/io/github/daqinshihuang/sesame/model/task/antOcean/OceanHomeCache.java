package io.github.daqinshihuang.sesame.model.task.antOcean;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 神奇海洋「轮内快照缓存」：把同一轮里重复拉取的主页/海域详情合并成一次请求。
 *
 * <p>现状问题（AntOcean.java）：
 * <ul>
 *   <li>{@code queryHomePage()} 在 run() 开头拉了一次，{@code autocleanOcean()} 只为了读
 *       {@code canCleanLaterTime} 又整份重拉一次；</li>
 *   <li>{@code querySeaAreaDetailList()} 被 {@code queryMiscInfo()}、{@code createSeaAreaExtraCollect()}、
 *       {@code openWAIT_FOR_UNLOCK()} 三处各自调用，一轮最多打 3 次同一接口；</li>
 *   <li>摸鱼流程里 {@code antfishQueryHomePage()} 刚查完，{@code touchfish()} 又重拉一次摸鱼主页。</li>
 * </ul>
 *
 * <p>用法：多个具名槽位各自 TTL（默认 30 秒），加载结果为空/异常不写缓存并返回 null；
 * 写操作（清理/迎回拼图/解锁海域/摸鱼/领摸鱼任务奖励）后按 key
 * {@link #invalidate(String)}，跨轮在 run() 开头 {@link #invalidateAll()} 清空。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class OceanHomeCache {

    /** 快照加载器：返回原始响应字符串。 */
    public interface Loader {
        String load();
    }

    /** 海洋主页（queryHomePage）。 */
    public static final String KEY_HOME_PAGE = "homePage";
    /** 海域详情列表（querySeaAreaDetailList）。 */
    public static final String KEY_SEA_AREA = "seaAreaDetail";
    /** 摸鱼主页（antfishHomepage）。 */
    public static final String KEY_ANTFISH_HOME = "antfishHome";

    /** 默认快照有效期：30 秒（够覆盖一轮各步骤，又不至于跨轮读到旧数据）。 */
    public static final long DEFAULT_TTL_MS = 30_000L;

    private static final class Entry {
        final String raw;
        final long at;

        Entry(String raw, long at) {
            this.raw = raw;
            this.at = at;
        }
    }

    private final long ttlMs;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private int hits;
    private int misses;
    private int failures;
    private int invalidations;

    public OceanHomeCache() {
        this(DEFAULT_TTL_MS);
    }

    public OceanHomeCache(long ttlMs) {
        this.ttlMs = Math.max(0L, ttlMs);
    }

    private static String norm(String key) {
        return key == null ? "" : key.trim();
    }

    /**
     * 取指定槽位快照：命中未过期缓存直接返回；否则调用 loader 重新加载。
     * 加载结果为空或异常返回 null（不写缓存），由调用方按「本轮不可用」处理。
     */
    public synchronized String get(String key, Loader loader, long nowMillis) {
        String k = norm(key);
        if (isValid(k, nowMillis)) {
            hits++;
            return entries.get(k).raw;
        }
        misses++;
        String raw = null;
        try {
            raw = loader == null ? null : loader.load();
        } catch (Throwable ignored) {
            raw = null;
        }
        if (raw == null || raw.trim().isEmpty()) {
            failures++;
            return null;
        }
        entries.put(k, new Entry(raw, nowMillis));
        return raw;
    }

    /** 槽位当前是否有效（存在且未过期）。 */
    public synchronized boolean isValid(String key, long nowMillis) {
        Entry e = entries.get(norm(key));
        return e != null && ttlMs > 0L && nowMillis - e.at < ttlMs;
    }

    /** 直接写入快照（已有响应可复用时）。空串/空白不写入。 */
    public synchronized void put(String key, String raw, long nowMillis) {
        if (raw == null || raw.trim().isEmpty()) {
            return;
        }
        entries.put(norm(key), new Entry(raw, nowMillis));
    }

    /** 失效单个槽位（写操作后调用）。 */
    public synchronized void invalidate(String key) {
        entries.remove(norm(key));
        invalidations++;
    }

    /** 清空全部槽位（跨轮开头调用）。 */
    public synchronized void invalidateAll() {
        entries.clear();
        invalidations++;
    }

    /** 只看当前缓存内容，不触发加载。 */
    public synchronized String peek(String key) {
        Entry e = entries.get(norm(key));
        return e == null ? null : e.raw;
    }

    public synchronized long ttlMs() {
        return ttlMs;
    }

    public synchronized int hits() {
        return hits;
    }

    public synchronized int misses() {
        return misses;
    }

    public synchronized int failures() {
        return failures;
    }

    public synchronized int invalidations() {
        return invalidations;
    }

    public synchronized void resetStats() {
        hits = 0;
        misses = 0;
        failures = 0;
        invalidations = 0;
    }
}
