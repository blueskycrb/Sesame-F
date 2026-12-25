package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ThemePackagePolicyTest {

    @Test
    public void cleanTextRemovesControlCharsAndCollapsesWhitespace() {
        assertEquals("My Theme", ThemePackagePolicy.cleanText("  My\u0000\n\t Theme\u2028  "));
        assertEquals("", ThemePackagePolicy.cleanText("  \u001F\u2029  "));
        assertEquals("", ThemePackagePolicy.cleanText(null));
        assertEquals("my-theme", ThemePackagePolicy.cleanText("my-theme"));
    }

    @Test
    public void displayTextTruncatesAndFallsBack() {
        assertEquals("未命名主题", ThemePackagePolicy.displayText("\u0000\n", 16));
        assertEquals("abc…", ThemePackagePolicy.displayText("abcdef", 4));
        assertEquals("abc", ThemePackagePolicy.displayText("abc", 4));
    }

    @Test
    public void isValidVersionRejectsGarbage() {
        assertTrue(ThemePackagePolicy.isValidVersion("1.0"));
        assertTrue(ThemePackagePolicy.isValidVersion("v2.3.4"));
        assertTrue(ThemePackagePolicy.isValidVersion("V10.0.1-beta.2"));
        assertFalse(ThemePackagePolicy.isValidVersion(""));
        assertFalse(ThemePackagePolicy.isValidVersion("abc"));
        assertFalse(ThemePackagePolicy.isValidVersion("1.2.3.4.5"));
        assertFalse(ThemePackagePolicy.isValidVersion("1..2"));
        assertFalse(ThemePackagePolicy.isValidVersion("1.0/evil"));
        assertFalse(ThemePackagePolicy.isValidVersion("1.0-beta\ninjected"));
    }

    @Test
    public void propsBudgetsEnforceBoundaries() {
        assertTrue(ThemePackagePolicy.isPropsDepthAllowed(8));
        assertFalse(ThemePackagePolicy.isPropsDepthAllowed(9));
        assertTrue(ThemePackagePolicy.isPropsCountAllowed(64));
        assertFalse(ThemePackagePolicy.isPropsCountAllowed(65));
        assertTrue(ThemePackagePolicy.isPropsKeyAllowed("backgroundLight"));
        assertFalse(ThemePackagePolicy.isPropsKeyAllowed(null));
        assertFalse(ThemePackagePolicy.isPropsKeyAllowed(new String(new char[49]).replace('\0', 'a')));
        assertTrue(ThemePackagePolicy.isPropsStringAllowed("ok"));
        assertFalse(ThemePackagePolicy.isPropsStringAllowed(new String(new char[4097]).replace('\0', 'x')));
        assertTrue(ThemePackagePolicy.isPropsArrayAllowed(64));
        assertFalse(ThemePackagePolicy.isPropsArrayAllowed(65));
    }

    @Test
    public void zipEntryPathRejectsTraversalAndControlChars() {
        assertTrue(ThemePackagePolicy.isValidZipEntryPath("theme.json"));
        assertTrue(ThemePackagePolicy.isValidZipEntryPath("preview.webp"));
        assertTrue(ThemePackagePolicy.isValidZipEntryPath("assets/"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath("../theme.json"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath("a/../../b.png"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath("/etc/passwd"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath("a\\b.png"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath("C:theme.png"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath("a//b.png"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath("a/\u0000b.png"));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath(""));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath(null));
        assertFalse(ThemePackagePolicy.isValidZipEntryPath(new String(new char[81]).replace('\0', 'a')));
    }

    @Test
    public void exportFileNameIsSafe() {
        assertEquals("theme-blue-v1.0.sftheme", ThemePackagePolicy.exportFileName("blue", "1.0"));
        assertEquals("theme-my_theme-v2.sftheme", ThemePackagePolicy.exportFileName("my_theme", "v2"));
        assertEquals("theme-untitled-v1.0.sftheme", ThemePackagePolicy.exportFileName("...", ""));
        assertFalse(ThemePackagePolicy.exportFileName("../../evil", "1.0").contains("/"));
    }

    @Test
    public void dialogTextsAreCleanAndBounded() {
        String over = ThemePackagePolicy.overwriteDialogText("v1「A\u0000B」", "v2「C\u2028D」", "修复\n\u001F若干问题");
        assertFalse(over.contains("\u0000"));
        assertFalse(over.contains("\n"));
        assertTrue(over.contains("未提供更新说明") || over.contains("修复 若干问题"));
        String deleteText = ThemePackagePolicy.deleteDialogText("X".repeat(200));
        assertTrue(deleteText.contains("…"));
        assertTrue(deleteText.length() <= 60);
        assertEquals("导入失败", ThemePackagePolicy.importFailedText("\u0000\n"));
        assertEquals("导出主题包失败", ThemePackagePolicy.exportFailedText(""));
        assertTrue(ThemePackagePolicy.exportDoneText("A\u0000B").contains("未命名主题") == false);
    }
}
