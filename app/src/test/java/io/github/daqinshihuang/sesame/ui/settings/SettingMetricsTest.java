package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SettingMetricsTest {

    @Test
    public void countsImportExportDeleteAndActionReject() {
        SettingMetrics.reset();
        SettingMetrics.onImportAccepted();
        SettingMetrics.onImportRejected();
        SettingMetrics.onExportDone();
        SettingMetrics.onExportFailed();
        SettingMetrics.onDeleteDone();
        SettingMetrics.onDeleteFailed();
        SettingMetrics.onActionRejected();
        SettingMetrics.onTimeFallback();
        SettingMetrics.onTimeSlotRejected();
        assertEquals(1, SettingMetrics.importOk());
        assertEquals(1, SettingMetrics.importFail());
        assertEquals(1, SettingMetrics.actionRejected());
        assertEquals(1, SettingMetrics.timeFallback());
        String summary = SettingMetrics.summary();
        assertTrue(summary.contains("import=1/1"));
        assertTrue(summary.contains("export=1/1"));
        assertTrue(summary.contains("delete=1/1"));
        assertTrue(summary.contains("rejected=1"));
        assertTrue(summary.contains("timeFallback=1"));
        assertTrue(summary.contains("timeSlotRejected=1"));
    }

    @Test
    public void countsThemeReloadSkipAndWriteCoalescing() {
        SettingMetrics.reset();
        SettingMetrics.onThemeReload();
        SettingMetrics.onThemeReloadSkipped();
        SettingMetrics.onThemeCleanupSkipped();
        SettingMetrics.onThemeWriteQueued();
        SettingMetrics.onThemeWriteDedup();
        SettingMetrics.onThemeWriteFlushed(3);
        SettingMetrics.onThemeWriteFlushed(0);
        SettingMetrics.onBindingWriteSkipped();
        assertEquals(1, SettingMetrics.themeReload());
        assertEquals(1, SettingMetrics.themeReloadSkipped());
        assertEquals(1, SettingMetrics.themeWriteQueued());
        assertEquals(1, SettingMetrics.themeWriteDedup());
        assertEquals(1, SettingMetrics.themeWriteFlushed());
        assertEquals(3, SettingMetrics.themeWriteSaved());
        assertEquals(1, SettingMetrics.bindingWriteSkipped());
        String summary = SettingMetrics.summary();
        assertTrue(summary.contains("themeReload=1/1"));
        assertTrue(summary.contains("cleanupSkip=1"));
        assertTrue(summary.contains("themeWrite=1/1"));
        assertTrue(summary.contains("batches=1/3"));
        assertTrue(summary.contains("bindingSkip=1"));
    }

    @Test
    public void resetClearsAll() {
        SettingMetrics.onImportAccepted();
        SettingMetrics.onThemeWriteFlushed(2);
        SettingMetrics.reset();
        assertEquals(0, SettingMetrics.importOk());
        assertEquals(0, SettingMetrics.themeWriteSaved());
        assertEquals(0, SettingMetrics.themeWriteFlushed());
        // 顺序：先重置，再计数
        SettingMetrics.reset();
        SettingMetrics.onModeSwitch();
        SettingMetrics.onThemeWriteFlushed(1);
        assertTrue(SettingMetrics.summary().contains("mode=1/0"));
    }
}
