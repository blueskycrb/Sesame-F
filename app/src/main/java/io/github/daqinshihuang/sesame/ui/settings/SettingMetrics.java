package io.github.daqinshihuang.sesame.ui.settings;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 「设置」链路的原子计数：导入/导出/删除/模式切换、时间解析回退、搜索截断、
 * 主题偏好重载跳过与写盘合并、绑定写入跳过。{@link #summary()} 输出单行便于日志或调试页展示。
 */
public final class SettingMetrics {

    private static final AtomicLong IMPORT_OK = new AtomicLong();
    private static final AtomicLong IMPORT_FAIL = new AtomicLong();
    private static final AtomicLong EXPORT_OK = new AtomicLong();
    private static final AtomicLong EXPORT_FAIL = new AtomicLong();
    private static final AtomicLong DELETE_OK = new AtomicLong();
    private static final AtomicLong DELETE_FAIL = new AtomicLong();
    private static final AtomicLong MODE_SWITCH = new AtomicLong();
    private static final AtomicLong MODE_SWITCH_SKIP = new AtomicLong();
    private static final AtomicLong ACTION_REJECTED = new AtomicLong();
    private static final AtomicLong TIME_FALLBACK = new AtomicLong();
    private static final AtomicLong TIME_SLOT_REJECTED = new AtomicLong();
    private static final AtomicLong THEME_RELOAD = new AtomicLong();
    private static final AtomicLong THEME_RELOAD_SKIP = new AtomicLong();
    private static final AtomicLong THEME_CLEANUP_SKIP = new AtomicLong();
    private static final AtomicLong THEME_WRITE_QUEUED = new AtomicLong();
    private static final AtomicLong THEME_WRITE_DEDUP = new AtomicLong();
    private static final AtomicLong THEME_WRITE_FLUSHED = new AtomicLong();
    private static final AtomicLong THEME_WRITE_SAVED = new AtomicLong();
    private static final AtomicLong BINDING_WRITE_SKIP = new AtomicLong();

    private SettingMetrics() {
    }

    public static void onImportAccepted() {
        IMPORT_OK.incrementAndGet();
    }

    public static void onImportRejected() {
        IMPORT_FAIL.incrementAndGet();
    }

    public static void onExportDone() {
        EXPORT_OK.incrementAndGet();
    }

    public static void onExportFailed() {
        EXPORT_FAIL.incrementAndGet();
    }

    public static void onDeleteDone() {
        DELETE_OK.incrementAndGet();
    }

    public static void onDeleteFailed() {
        DELETE_FAIL.incrementAndGet();
    }

    public static void onModeSwitch() {
        MODE_SWITCH.incrementAndGet();
    }

    public static void onModeSwitchSkipped() {
        MODE_SWITCH_SKIP.incrementAndGet();
    }

    public static void onActionRejected() {
        ACTION_REJECTED.incrementAndGet();
    }

    public static void onTimeFallback() {
        TIME_FALLBACK.incrementAndGet();
    }

    public static void onTimeSlotRejected() {
        TIME_SLOT_REJECTED.incrementAndGet();
    }

    public static void onThemeReload() {
        THEME_RELOAD.incrementAndGet();
    }

    public static void onThemeReloadSkipped() {
        THEME_RELOAD_SKIP.incrementAndGet();
    }

    public static void onThemeCleanupSkipped() {
        THEME_CLEANUP_SKIP.incrementAndGet();
    }

    public static void onThemeWriteQueued() {
        THEME_WRITE_QUEUED.incrementAndGet();
    }

    public static void onThemeWriteDedup() {
        THEME_WRITE_DEDUP.incrementAndGet();
    }

    public static void onThemeWriteFlushed(int batchSize) {
        if (batchSize <= 0) return;
        THEME_WRITE_FLUSHED.incrementAndGet();
        THEME_WRITE_SAVED.addAndGet(batchSize);
    }

    public static void onBindingWriteSkipped() {
        BINDING_WRITE_SKIP.incrementAndGet();
    }

    public static long importOk() {
        return IMPORT_OK.get();
    }

    public static long importFail() {
        return IMPORT_FAIL.get();
    }

    public static long actionRejected() {
        return ACTION_REJECTED.get();
    }

    public static long timeFallback() {
        return TIME_FALLBACK.get();
    }

    public static long themeReload() {
        return THEME_RELOAD.get();
    }

    public static long themeReloadSkipped() {
        return THEME_RELOAD_SKIP.get();
    }

    public static long themeWriteQueued() {
        return THEME_WRITE_QUEUED.get();
    }

    public static long themeWriteDedup() {
        return THEME_WRITE_DEDUP.get();
    }

    public static long themeWriteSaved() {
        return THEME_WRITE_SAVED.get();
    }

    public static long themeWriteFlushed() {
        return THEME_WRITE_FLUSHED.get();
    }

    public static long bindingWriteSkipped() {
        return BINDING_WRITE_SKIP.get();
    }

    /** 单行摘要：便于在日志/调试输出里一眼看出哪些路径被跳过、合并了多少次写盘。 */
    public static String summary() {
        return "settings import=" + IMPORT_OK.get() + "/" + IMPORT_FAIL.get()
                + " export=" + EXPORT_OK.get() + "/" + EXPORT_FAIL.get()
                + " delete=" + DELETE_OK.get() + "/" + DELETE_FAIL.get()
                + " mode=" + MODE_SWITCH.get() + "/" + MODE_SWITCH_SKIP.get()
                + " rejected=" + ACTION_REJECTED.get()
                + " timeFallback=" + TIME_FALLBACK.get()
                + " timeSlotRejected=" + TIME_SLOT_REJECTED.get()
                + " themeReload=" + THEME_RELOAD.get() + "/" + THEME_RELOAD_SKIP.get()
                + " cleanupSkip=" + THEME_CLEANUP_SKIP.get()
                + " themeWrite=" + THEME_WRITE_QUEUED.get() + "/" + THEME_WRITE_DEDUP.get()
                + " batches=" + THEME_WRITE_FLUSHED.get() + "/" + THEME_WRITE_SAVED.get()
                + " bindingSkip=" + BINDING_WRITE_SKIP.get();
    }

    /** 测试隔离用：全部计数清零。 */
    public static void reset() {
        IMPORT_OK.set(0);
        IMPORT_FAIL.set(0);
        EXPORT_OK.set(0);
        EXPORT_FAIL.set(0);
        DELETE_OK.set(0);
        DELETE_FAIL.set(0);
        MODE_SWITCH.set(0);
        MODE_SWITCH_SKIP.set(0);
        ACTION_REJECTED.set(0);
        TIME_FALLBACK.set(0);
        TIME_SLOT_REJECTED.set(0);
        THEME_RELOAD.set(0);
        THEME_RELOAD_SKIP.set(0);
        THEME_CLEANUP_SKIP.set(0);
        THEME_WRITE_QUEUED.set(0);
        THEME_WRITE_DEDUP.set(0);
        THEME_WRITE_FLUSHED.set(0);
        THEME_WRITE_SAVED.set(0);
        BINDING_WRITE_SKIP.set(0);
    }
}
