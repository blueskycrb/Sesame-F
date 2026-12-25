package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AppearancePoliciesTest {

    @Test
    public void bindingPolicyMapsValuesAndHints() {
        assertEquals("true", AppearanceBindingPolicy.booleanValue(true));
        assertEquals("false", AppearanceBindingPolicy.booleanValue(false));

        assertEquals("off", AppearanceBindingPolicy.glassLevelValue("OFF"));
        assertEquals("standard", AppearanceBindingPolicy.glassLevelValue("STANDARD"));
        assertEquals("enhanced", AppearanceBindingPolicy.glassLevelValue("ENHANCED"));
        assertEquals("off", AppearanceBindingPolicy.glassLevelValue("bogus"));
        assertEquals("关闭", AppearanceBindingPolicy.glassLevelLabel("off"));
        assertEquals("标准", AppearanceBindingPolicy.glassLevelLabel("standard"));
        assertEquals("增强", AppearanceBindingPolicy.glassLevelLabel("enhanced"));

        assertEquals("weak", AppearanceBindingPolicy.refractionValue("WEAK"));
        assertEquals("medium", AppearanceBindingPolicy.refractionValue("MEDIUM"));
        assertEquals("strong", AppearanceBindingPolicy.refractionValue("STRONG"));

        assertTrue(AppearanceBindingPolicy.isLocked(false, true));
        assertFalse(AppearanceBindingPolicy.isLocked(true, true));
        assertFalse(AppearanceBindingPolicy.isLocked(false, false));
        assertTrue(AppearanceBindingPolicy.managedHint("经典").contains("经典"));
        assertTrue(AppearanceBindingPolicy.lockedHint("关闭").contains("关闭"));
    }

    @Test
    public void iconPolicyRequiresConfirmAndVerification() {
        assertFalse(IconVisibilityPolicy.isValidTarget(true, true));
        assertFalse(IconVisibilityPolicy.isValidTarget(false, false));
        assertTrue(IconVisibilityPolicy.isValidTarget(false, true));

        assertTrue(IconVisibilityPolicy.confirmTitle(true).contains("隐藏"));
        assertTrue(IconVisibilityPolicy.confirmTitle(false).contains("恢复"));
        assertTrue(IconVisibilityPolicy.confirmText(true).contains("恢复"));
        assertTrue(IconVisibilityPolicy.confirmText(false).contains("恢复"));

        assertTrue(IconVisibilityPolicy.verify(true, true));
        assertFalse(IconVisibilityPolicy.verify(true, false));
        assertTrue(IconVisibilityPolicy.resultText(true).contains("隐藏"));
        assertTrue(IconVisibilityPolicy.resultText(false).contains("恢复"));
        assertFalse(IconVisibilityPolicy.failText().isEmpty());
    }

    @Test
    public void uiModePolicySingleWritePath() {
        // 有私有副本时以副本为准（说明上次写共享目录失败，内存/文件可能不一致）
        assertTrue(UiModePolicy.readFollowSystem(true, true, false));
        assertFalse(UiModePolicy.readFollowSystem(true, false, true));
        // 没有副本时读 AppConfig，缺省 true
        assertTrue(UiModePolicy.readFollowSystem(false, false, Boolean.TRUE));
        assertFalse(UiModePolicy.readFollowSystem(false, true, Boolean.FALSE));
        assertTrue(UiModePolicy.readFollowSystem(false, false, null));

        assertTrue(UiModePolicy.readDarkMode(true, true, false));
        assertFalse(UiModePolicy.readDarkMode(true, false, true));
        assertTrue(UiModePolicy.readDarkMode(false, false, Boolean.TRUE));
        assertFalse(UiModePolicy.readDarkMode(false, true, Boolean.FALSE));
        assertFalse(UiModePolicy.readDarkMode(false, true, null));

        assertFalse(UiModePolicy.shouldWriteLegacy(true));
        assertTrue(UiModePolicy.shouldWriteLegacy(false));
        assertTrue(UiModePolicy.shouldClearLegacy(true));
        assertFalse(UiModePolicy.shouldClearLegacy(false));
    }

    @Test
    public void permissionPolicyRefreshesSummary() {
        assertTrue(PermissionRefreshPolicy.fileSummary(true).startsWith("已授权"));
        assertTrue(PermissionRefreshPolicy.fileSummary(false).startsWith("未授权"));
        assertTrue(PermissionRefreshPolicy.grantedToast().contains("已授权"));
        assertTrue(PermissionRefreshPolicy.requestFailedToast().contains("失败"));
        assertTrue(PermissionRefreshPolicy.shouldShowBatteryRequest(true, false));
        assertFalse(PermissionRefreshPolicy.shouldShowBatteryRequest(true, true));
        assertFalse(PermissionRefreshPolicy.shouldShowBatteryRequest(false, false));
    }
}
