package io.github.daqinshihuang.sesame.data.config;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 配置链路观测指标（全局静态计数）。
 * <p>配置优化后大量路径会「跳过」：跳过写盘、跳过迁移解析、跳过 IdMap 重载、搜索索引命中。
 * 这些跳过是否真的发生、比例如何，光看日志难以判断；这里提供无锁原子计数与一行摘要，
 * 便于在日志或调试面板中确认优化生效。
 */
public final class ConfigMetrics {

    private static final AtomicLong LOADS = new AtomicLong();
    private static final AtomicLong LOAD_SYNC_REUSE = new AtomicLong();
    private static final AtomicLong APP_SAVES = new AtomicLong();
    private static final AtomicLong APP_SAVE_SKIPPED = new AtomicLong();
    private static final AtomicLong V2_SAVES = new AtomicLong();
    private static final AtomicLong V2_SAVE_SKIPPED = new AtomicLong();
    private static final AtomicLong PRELOAD_LOADS = new AtomicLong();
    private static final AtomicLong PRELOAD_SKIPPED = new AtomicLong();
    private static final AtomicLong MIGRATIONS = new AtomicLong();
    private static final AtomicLong SEARCHES = new AtomicLong();
    private static final AtomicLong SEARCH_HITS = new AtomicLong();

    private ConfigMetrics() {
    }

    public static void onLoad() {
        LOADS.incrementAndGet();
    }

    public static void onLoadSyncReuse() {
        LOAD_SYNC_REUSE.incrementAndGet();
    }

    public static void onAppSave() {
        APP_SAVES.incrementAndGet();
    }

    public static void onAppSaveSkipped() {
        APP_SAVE_SKIPPED.incrementAndGet();
    }

    public static void onV2Save() {
        V2_SAVES.incrementAndGet();
    }

    public static void onV2SaveSkipped() {
        V2_SAVE_SKIPPED.incrementAndGet();
    }

    public static void onPreloadLoad() {
        PRELOAD_LOADS.incrementAndGet();
    }

    public static void onPreloadSkip() {
        PRELOAD_SKIPPED.incrementAndGet();
    }

    public static void onMigration(int mask) {
        MIGRATIONS.incrementAndGet();
    }

    public static void onSearch(int hits) {
        SEARCHES.incrementAndGet();
        SEARCH_HITS.addAndGet(hits);
    }

    public static long loads() {
        return LOADS.get();
    }

    public static long loadSyncReuse() {
        return LOAD_SYNC_REUSE.get();
    }

    public static long appSaves() {
        return APP_SAVES.get();
    }

    public static long appSaveSkipped() {
        return APP_SAVE_SKIPPED.get();
    }

    public static long v2Saves() {
        return V2_SAVES.get();
    }

    public static long v2SaveSkipped() {
        return V2_SAVE_SKIPPED.get();
    }

    public static long preloadLoads() {
        return PRELOAD_LOADS.get();
    }

    public static long preloadSkipped() {
        return PRELOAD_SKIPPED.get();
    }

    public static long migrations() {
        return MIGRATIONS.get();
    }

    public static long searches() {
        return SEARCHES.get();
    }

    public static long searchHits() {
        return SEARCH_HITS.get();
    }

    /** 单行摘要，便于直接写入日志。 */
    public static String summary() {
        return "config{loads=" + LOADS.get()
                + ", syncReuse=" + LOAD_SYNC_REUSE.get()
                + ", appSaves=" + APP_SAVES.get()
                + ", appSkipped=" + APP_SAVE_SKIPPED.get()
                + ", v2Saves=" + V2_SAVES.get()
                + ", v2Skipped=" + V2_SAVE_SKIPPED.get()
                + ", preloadLoads=" + PRELOAD_LOADS.get()
                + ", preloadSkipped=" + PRELOAD_SKIPPED.get()
                + ", migrations=" + MIGRATIONS.get()
                + ", searches=" + SEARCHES.get()
                + ", searchHits=" + SEARCH_HITS.get() + "}";
    }

    /** 仅测试使用：清零全部计数。 */
    public static void reset() {
        LOADS.set(0);
        LOAD_SYNC_REUSE.set(0);
        APP_SAVES.set(0);
        APP_SAVE_SKIPPED.set(0);
        V2_SAVES.set(0);
        V2_SAVE_SKIPPED.set(0);
        PRELOAD_LOADS.set(0);
        PRELOAD_SKIPPED.set(0);
        MIGRATIONS.set(0);
        SEARCHES.set(0);
        SEARCH_HITS.set(0);
    }
}
