package io.github.daqinshihuang.sesame.model.task.antDodo;

/**
 * 神奇物种「首页快照」单轮缓存：把一轮内多处 {@code homePage()} 合并成一次请求。
 *
 * <p>现状问题（AntDodo.java）：一轮执行里 {@code dodoInfo}、{@code collectAnimalCard}、
 * {@code scratchAnimalCard}、{@code checkAnimalAndGiftToFriend}、{@code getEndDateTime}
 * 都会各自调用 {@code AntDodoRpcCall.homePage()}，同一份首页数据被重复拉取 3~5 次；
 * {@code isLastDay()} 还会在 propList 的道具循环里每道具再拉一次。
 * 既浪费请求预算，也放大风控面。
 *
 * <p>用法：一轮共享一个实例；拿到快照用 {@link #get(Loader, long)}；
 * 发生写操作（抽卡/用道具/刮卡）后调用 {@link #invalidate()}，
 * 让后续步骤看到更新后的 {@code curCollection/limit}，而不是旧快照。
 * TTL 只挡「无变更时的重复读」，过期后重新加载；加载失败/空串不写缓存并返回 null。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖，线程安全。
 */
public final class DodoHomeCache {

    /** 首页快照加载器；返回原始响应字符串。 */
    public interface Loader {
        String load();
    }

    /** 默认快照有效期：30 秒（一轮抽卡循环含节奏等待通常在此之内）。 */
    public static final long DEFAULT_TTL_MS = 30_000L;

    private final long ttlMs;
    private String cached;
    private long cachedAt;
    private int hits;
    private int misses;
    private int failures;
    private int invalidations;

    public DodoHomeCache() {
        this(DEFAULT_TTL_MS);
    }

    public DodoHomeCache(long ttlMs) {
        this.ttlMs = Math.max(0L, ttlMs);
    }

    /**
     * 取首页快照：命中未过期缓存直接返回；否则调用 {@code loader} 重新加载。
     * 加载结果为空或异常时返回 null（不写缓存），由调用方按「会话不可用」处理。
     */
    public synchronized String get(Loader loader, long nowMillis) {
        if (isValid(nowMillis)) {
            hits++;
            return cached;
        }
        misses++;
        String raw = null;
        try {
            raw = loader == null ? null : loader.load();
        } catch (Throwable ignored) {
            raw = null;
        }
        if (raw == null || raw.trim().isEmpty()) {
            // 失效/过期后加载失败：不返回旧快照（避免用过期 limit/curCollection 做决策）
            failures++;
            return null;
        }
        cached = raw;
        cachedAt = nowMillis;
        return cached;
    }

    /** 当前缓存是否有效（存在且未过期）。 */
    public synchronized boolean isValid(long nowMillis) {
        return cached != null && !cached.isEmpty()
                && ttlMs > 0L && nowMillis - cachedAt < ttlMs;
    }

    /** 写操作（抽卡/用道具/刮卡）后主动失效，下一次 get 重新加载。 */
    public synchronized void invalidate() {
        cached = null;
        cachedAt = 0L;
        invalidations++;
    }

    /** 直接写入快照（已有响应可复用时）。 */
    public synchronized void put(String raw, long nowMillis) {
        if (raw != null && !raw.trim().isEmpty()) {
            cached = raw;
            cachedAt = nowMillis;
        }
    }

    public synchronized String peek() {
        return cached;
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
