package io.github.daqinshihuang.sesame.model.task.antStall;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 蚂蚁新村「轮内快照缓存」：把同一轮里重复拉取的主页/摊位列表/邀请排行合并成一次请求。
 *
 * <p>现状问题（AntStall.java）：
 * <ul>
 *   <li>{@code querySelfHome()} 在 {@code run()} 开头拉一次，{@code unlockNewVillage()}、
 *       {@code ANTSTALL_TASK_taojinbihuanduan} 任务里又各自整份重拉；跨村时 {@code selfHome}
 *       还会再打一次，一轮最多 4~5 次 {@code com.alipay.antstall.self.home}；</li>
 *   <li>{@code shopList()} 被 {@code closeShop()}（收摊）与 {@code openShop()}（摆摊）
 *       各拉一次，一轮最多 2 次同一接口；</li>
 *   <li>{@code rankInviteOpen()} 在 {@code inviteOpenShop(seatId)} 中每次调用都重拉，
 *       两个空闲座位 + 请走成功后的邀请，一轮最多 3 次；</li>
 *   <li>同一轮里同一份数据前后使用，写操作之后又没有失效，容易拿旧座位/旧摊位状态做判断。</li>
 * </ul>
 *
 * <p>用法：多个具名槽位各自 TTL（默认 30 秒），加载结果为空/异常不写缓存并返回 null；
 * 写操作（结算/收摊/摆摊/解锁/捐赠）后按 key {@link #invalidate(String)}，
 * 跨轮在 {@code run()} 开头 {@link #invalidateAll()} 清空。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class StallHomeCache {

    /** 快照加载器：返回原始响应字符串。 */
    public interface Loader {
        String load();
    }

    /** 新村自家主页（querySelfHome）。 */
    public static final String KEY_SELF_HOME = "selfHome";
    /** 我的摊位列表（shopList）。 */
    public static final String KEY_SHOP_LIST = "shopList";
    /** 邀请摆摊排行（rankInviteOpen）。 */
    public static final String KEY_RANK_INVITE_OPEN = "rankInviteOpen";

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

    public StallHomeCache() {
        this(DEFAULT_TTL_MS);
    }

    public StallHomeCache(long ttlMs) {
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
