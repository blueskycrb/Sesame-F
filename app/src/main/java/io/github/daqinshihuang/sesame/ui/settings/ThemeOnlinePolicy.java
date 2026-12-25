package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 在线主题的安装/取消/失败提示与下载缓存清理判定。
 *
 * <p>下载的完整主题包只是导入中转：导入结束后不删，就会在 {@code cacheDir/theme_online}
 * 里一装一份永久累积（单包上限 32MB）；这里把「哪些缓存文件可以清」的判定与各处文案收成一处。
 */
public final class ThemeOnlinePolicy {

    /** 下载缓存（.sftheme / .part）的保留时长：超过一天视为上次中断的残留 */
    private static final long DOWNLOAD_CACHE_MAX_AGE_MS = 24L * 60 * 60 * 1000;

    private ThemeOnlinePolicy() {
    }

    public static String installedToast(String name) {
        return "已安装并应用「" + (name == null ? "" : name) + "」";
    }

    public static String commitErrorFallback() {
        return "保存主题失败";
    }

    public static String installErrorFallback() {
        return "安装失败";
    }

    public static String cancelledToast() {
        return "已取消下载";
    }

    public static String removeTitle() {
        return "删除订阅";
    }

    public static String removeText(String url) {
        return "将从订阅列表移除：\n" + (url == null ? "" : url);
    }

    public static String removeDoneToast() {
        return "已删除订阅";
    }

    public static long downloadCacheMaxAgeMs() {
        return DOWNLOAD_CACHE_MAX_AGE_MS;
    }

    /**
     * 下载缓存是否可删。
     * <p>只认 {@code .sftheme} 与 {@code .part}：预览目录、订阅缓存等其它文件不在此列；
     * 当前正在下载的目标（{@code inUse}）永远跳过，避免清掉自己。
     */
    public static boolean shouldDeleteDownloadCache(
            String fileName, long lastModified, long now, long maxAgeMs, boolean inUse) {
        if (inUse) return false;
        if (fileName == null) return false;
        if (!fileName.endsWith(".sftheme") && !fileName.endsWith(".part")) return false;
        if (maxAgeMs <= 0L) return false;
        long age = now - lastModified;
        return age > maxAgeMs;
    }
}
