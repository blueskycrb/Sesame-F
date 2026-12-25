package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SystemSettingsPolicyTest {

    @Test
    public void packageNameValidationAcceptsRealPackagesOnly() {
        assertTrue(SystemSettingsPolicy.isValidPackage("com.eg.android.AlipayGphone"));
        assertTrue(SystemSettingsPolicy.isValidPackage("io.github.daqinshihuang.sesame"));
        assertTrue(SystemSettingsPolicy.isValidPackage("a.b"));
        assertTrue(SystemSettingsPolicy.isValidPackage("com.example_1.app"));

        assertFalse(SystemSettingsPolicy.isValidPackage(null));
        assertFalse(SystemSettingsPolicy.isValidPackage(""));
        assertFalse(SystemSettingsPolicy.isValidPackage("   "));
        assertFalse(SystemSettingsPolicy.isValidPackage("ab"));
        assertFalse(SystemSettingsPolicy.isValidPackage("alipay"));
        assertFalse(SystemSettingsPolicy.isValidPackage(".com.example"));
        assertFalse(SystemSettingsPolicy.isValidPackage("com.example."));
        assertFalse(SystemSettingsPolicy.isValidPackage("com..example"));
        assertFalse(SystemSettingsPolicy.isValidPackage("com.exa mple"));
        assertFalse(SystemSettingsPolicy.isValidPackage("com.example;rm"));
        assertFalse(SystemSettingsPolicy.isValidPackage("com.example\n"));
        StringBuilder tooLong = new StringBuilder("com.");
        while (tooLong.length() <= 128) tooLong.append('a');
        assertFalse(SystemSettingsPolicy.isValidPackage(tooLong.toString()));
    }

    @Test
    public void filePermissionReadFailureIsTreatedAsNotGranted() {
        assertTrue(SystemSettingsPolicy.filePermissionGranted(Boolean.TRUE));
        assertFalse(SystemSettingsPolicy.filePermissionGranted(Boolean.FALSE));
        assertFalse(SystemSettingsPolicy.filePermissionGranted(null));
    }

    @Test
    public void retentionRangesAreClamped() {
        assertEquals(1, SystemSettingsPolicy.clampKeepDays(0));
        assertEquals(1, SystemSettingsPolicy.clampKeepDays(-10));
        assertEquals(3, SystemSettingsPolicy.clampKeepDays(3));
        assertEquals(30, SystemSettingsPolicy.clampKeepDays(31));
        assertEquals(50, SystemSettingsPolicy.clampMaxEntries(-1));
        assertEquals(50, SystemSettingsPolicy.clampMaxEntries(49));
        assertEquals(500, SystemSettingsPolicy.clampMaxEntries(500));
        assertEquals(10000, SystemSettingsPolicy.clampMaxEntries(10001));
    }

    @Test
    public void unchangedSliderValueIsNotPersisted() {
        assertFalse(SystemSettingsPolicy.shouldPersist(3, 3));
        assertTrue(SystemSettingsPolicy.shouldPersist(3, 4));
        assertTrue(SystemSettingsPolicy.shouldPersist(500, 50));
    }

    @Test
    public void textsAreStableForUiFeedback() {
        assertTrue(SystemSettingsPolicy.uiModeSaveFailedText().contains("共享配置保存失败"));
        assertTrue(SystemSettingsPolicy.notificationInvalidText().contains("无效"));
        assertTrue(SystemSettingsPolicy.notificationOpenFailedText().contains("手动打开"));
        assertTrue(SystemSettingsPolicy.batteryRequestFailedText().contains("后台权限"));
        assertEquals("已切换到稳定版", SystemSettingsPolicy.updateChannelSwitchedText("稳定版"));
        assertEquals("已切换到新渠道", SystemSettingsPolicy.updateChannelSwitchedText("  "));
        assertEquals("已切换到新渠道", SystemSettingsPolicy.updateChannelSwitchedText(null));
        assertTrue(SystemSettingsPolicy.clipboardUnavailableText("658552430").contains("658552430"));
    }
}
