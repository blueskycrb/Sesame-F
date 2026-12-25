package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LogActionPolicyTest {

    @Test
    public void shouldSaveOrderOnlyWhenDirty() {
        assertFalse(LogActionPolicy.shouldSaveOrder(false));
        assertTrue(LogActionPolicy.shouldSaveOrder(true));
    }

    @Test
    public void exportedTextSingleShowsPath() {
        assertEquals("已导出: /sdcard/Download/a.log", LogActionPolicy.exportedText(1, "/sdcard/Download/a.log"));
    }

    @Test
    public void exportedTextMultipleShowsCount() {
        assertEquals("已导出 3 个文件", LogActionPolicy.exportedText(3, "/ignored"));
    }

    @Test
    public void exportedTextToleratesNullPath() {
        assertEquals("已导出: ", LogActionPolicy.exportedText(1, null));
    }

    @Test
    public void emptyAndFailedTexts() {
        assertEquals("暂无可导出的日志", LogActionPolicy.exportEmptyText());
        assertEquals("导出失败", LogActionPolicy.exportFailedText());
    }

    @Test
    public void clearTextsDifferOnFailure() {
        assertEquals("已清空", LogActionPolicy.clearDoneText());
        assertEquals("清空失败，部分日志文件无法删除", LogActionPolicy.clearFailedText());
    }

    @Test
    public void orderSaveItemFeedsMainSaveToast() {
        assertEquals("标签顺序", LogActionPolicy.orderSaveItem());
        assertEquals(
                "「标签顺序」保存失败，请检查存储权限",
                MainSavePolicy.failureToast(LogActionPolicy.orderSaveItem())
        );
    }
}
