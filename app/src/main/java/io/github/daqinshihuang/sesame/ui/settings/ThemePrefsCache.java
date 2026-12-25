package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 主题设置值的加载/清理签名缓存。
 *
 * <p>基线每次打开任意页面（{@code MiuixBaseActivity.onCreate}）都会走一遍
 * {@code ThemePrefs.ensureLoaded}：列出已安装主题 → 扫描整个 SharedPreferences 做孤儿清理 →
 * 把每个主题的全部设置项、字体、UI 缩放重新读一遍并归一化 → 重新应用绑定。
 * 这一串在页面跳转时完全没有必要时重复。用「内置主题 + 已安装主题的 prefId 签名」判断是否需要重载：
 * 只有首次加载、导入/删除主题（主题列表变化）或显式 invalidate 后才重读；普通设置修改
 * 已经在 ThemePrefs 的内存 map 中同步更新。
 */
public final class ThemePrefsCache {

    private String loadedSignature;
    private String cleanedSignature;

    /** 签名变化或从未加载过时需要重载全部主题值。 */
    public synchronized boolean shouldReload(String signature) {
        return signature == null || !signature.equals(loadedSignature);
    }

    /** 签名变化或从未清理过时需要扫一遍孤儿配置；与重载同一次完成。 */
    public synchronized boolean shouldClean(String signature) {
        return signature == null || !signature.equals(cleanedSignature);
    }

    /** 标记本次签名已完成重载（若调用方同时做了清理，清理标记也一起推进）。 */
    public synchronized void markReloaded(String signature) {
        loadedSignature = signature;
        cleanedSignature = signature;
    }

    /** 强制下次 ensureLoaded 重新加载（重置/清空主题配置后用）。 */
    public synchronized void invalidate() {
        loadedSignature = null;
        cleanedSignature = null;
    }

    public synchronized boolean isLoaded() {
        return loadedSignature != null;
    }
}
