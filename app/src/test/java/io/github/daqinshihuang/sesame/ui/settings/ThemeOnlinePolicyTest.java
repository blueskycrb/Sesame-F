package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThemeOnlinePolicyTest {

    private static final long DAY = 24L * 60 * 60 * 1000;
    private static final long NOW = 1_800_000_000_000L;

    @Test
    public void texts() {
        assertEquals("已安装并应用「液态玻璃」", ThemeOnlinePolicy.installedToast("液态玻璃"));
        assertEquals("已安装并应用「」", ThemeOnlinePolicy.installedToast(null));
        assertEquals("保存主题失败", ThemeOnlinePolicy.commitErrorFallback());
        assertEquals("安装失败", ThemeOnlinePolicy.installErrorFallback());
        assertEquals("已取消下载", ThemeOnlinePolicy.cancelledToast());
        assertEquals("已删除订阅", ThemeOnlinePolicy.removeDoneToast());
        assertEquals("删除订阅", ThemeOnlinePolicy.removeTitle());
        assertTrue(ThemeOnlinePolicy.removeText("https://a/b.sftheme").contains("https://a/b.sftheme"));
    }

    @Test
    public void maxAgeIsOneDay() {
        assertEquals(DAY, ThemeOnlinePolicy.downloadCacheMaxAgeMs());
    }

    @Test
    public void deletesOnlyExpiredThemeAndPartFiles() {
        long old = NOW - DAY - 1000L;
        long fresh = NOW - 1000L;
        assertTrue(ThemeOnlinePolicy.shouldDeleteDownloadCache("a.sftheme", old, NOW, DAY, false));
        assertTrue(ThemeOnlinePolicy.shouldDeleteDownloadCache("a.sftheme.part", old, NOW, DAY, false));
        assertFalse(ThemeOnlinePolicy.shouldDeleteDownloadCache("a.sftheme", fresh, NOW, DAY, false));
        // 非缓存文件不碰
        assertFalse(ThemeOnlinePolicy.shouldDeleteDownloadCache("manifest.json", old, NOW, DAY, false));
        assertFalse(ThemeOnlinePolicy.shouldDeleteDownloadCache("preview.png", old, NOW, DAY, false));
        // 正在下载的目标跳过
        assertFalse(ThemeOnlinePolicy.shouldDeleteDownloadCache("a.sftheme", old, NOW, DAY, true));
        assertFalse(ThemeOnlinePolicy.shouldDeleteDownloadCache(null, old, NOW, DAY, false));
    }
}
