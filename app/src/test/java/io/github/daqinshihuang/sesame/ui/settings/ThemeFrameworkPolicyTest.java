package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThemeFrameworkPolicyTest {

    @Test
    public void displayNameCleansControlCharsAndWhitespace() {
        assertEquals("未命名主题", ThemeFrameworkPolicy.displayName(null));
        assertEquals("未命名主题", ThemeFrameworkPolicy.displayName(""));
        assertEquals("未命名主题", ThemeFrameworkPolicy.displayName("   \n\t "));
        assertEquals("夏日清凉", ThemeFrameworkPolicy.displayName("  夏日清凉  "));
        assertEquals("夏日 清凉", ThemeFrameworkPolicy.displayName("夏日\n\t清凉"));
        assertEquals("夏日 清凉 主题", ThemeFrameworkPolicy.displayName("夏日 \u2028 清凉   主题"));
        assertEquals("A B", ThemeFrameworkPolicy.displayName("A\u0000B"));
    }

    @Test
    public void displayNameTruncatesLongNames() {
        String exact = "abcdefghijklmnop";
        assertEquals(exact.length(), ThemeFrameworkPolicy.MAX_DISPLAY_NAME_LENGTH);
        assertEquals(exact, ThemeFrameworkPolicy.displayName(exact));
        String longName = exact + "qrs";
        String shown = ThemeFrameworkPolicy.displayName(longName);
        assertEquals(ThemeFrameworkPolicy.MAX_DISPLAY_NAME_LENGTH, shown.length());
        assertEquals("abcdefghijklmno…", shown);
    }

    @Test
    public void canStartActionGuardsBusyAndPendingConfirm() {
        assertTrue(ThemeFrameworkPolicy.canStartAction(false, false));
        assertFalse(ThemeFrameworkPolicy.canStartAction(true, false));
        assertFalse(ThemeFrameworkPolicy.canStartAction(false, true));
        assertFalse(ThemeFrameworkPolicy.canStartAction(true, true));
    }

    @Test
    public void resultTextsUseCleanDisplayName() {
        assertEquals("已切换为「夏日清凉」", ThemeFrameworkPolicy.switchSuccessText("夏日清凉"));
        assertEquals("切换主题失败，已保留「夏日 清凉」", ThemeFrameworkPolicy.switchFailedText("夏日\n清凉"));
        assertEquals("已导入并应用「未命名主题」", ThemeFrameworkPolicy.importDoneText(null));
        assertEquals("已删除「夏日清凉」", ThemeFrameworkPolicy.deleteDoneText("夏日清凉", false));
        assertEquals("已删除「夏日清凉」，已回退到默认主题", ThemeFrameworkPolicy.deleteDoneText("夏日清凉", true));
        assertEquals("主题不存在或已删除", ThemeFrameworkPolicy.deleteMissingText());
        assertEquals("删除失败", ThemeFrameworkPolicy.deleteFailedText());
        assertEquals("导入失败", ThemeFrameworkPolicy.importFailedFallbackText());
        assertEquals("无法打开在线主题页面", ThemeFrameworkPolicy.openOnlineFailedText());
        assertTrue(ThemeFrameworkPolicy.busyText().contains("稍后再试"));
    }
}
