package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class CloudRestorePolicyTest {

    @Test
    public void recordTextAppendsSuffixOnlyWhenSaveFailed() {
        assertEquals("备份成功", CloudRestorePolicy.recordText(true, "备份成功"));
        assertEquals("备份成功（本次结果未能写入备份记录）",
                CloudRestorePolicy.recordText(false, "备份成功"));
    }

    @Test
    public void tempWriteFailureTextMentionsStorage() {
        assertEquals("无法写入临时文件，请检查存储空间",
                CloudRestorePolicy.tempWriteFailedText());
    }

    @Test
    public void restoreMessageCoversAllOutcomes() {
        assertEquals("还原完成：全局配置、趋势历史(3)",
                CloudRestorePolicy.restoreMessage(
                        Arrays.asList("全局配置", "趋势历史(3)"), Collections.emptyList()));
        assertEquals("还原失败，以下内容未能写入：账号配置",
                CloudRestorePolicy.restoreMessage(
                        Collections.emptyList(), Collections.singletonList("账号配置")));
        assertEquals("部分还原完成：全局配置；未能写入：账号配置、能量统计",
                CloudRestorePolicy.restoreMessage(
                        Collections.singletonList("全局配置"),
                        Arrays.asList("账号配置", "能量统计")));
        assertEquals("所选内容在备份包中不存在或还原失败",
                CloudRestorePolicy.restoreMessage(
                        Collections.emptyList(), Collections.emptyList()));
    }

    @Test
    public void partialOnlyWhenBothSidesPresent() {
        assertTrue(CloudRestorePolicy.isPartial(
                Collections.singletonList("全局配置"), Collections.singletonList("账号配置")));
        assertFalse(CloudRestorePolicy.isPartial(
                Collections.singletonList("全局配置"), Collections.emptyList()));
        assertFalse(CloudRestorePolicy.isPartial(
                Collections.emptyList(), Collections.singletonList("账号配置")));
    }

    @Test
    public void successRequiresAtLeastOneRestoredItem() {
        assertTrue(CloudRestorePolicy.restoreSucceeded(
                Collections.singletonList("全局配置"), Collections.singletonList("账号配置")));
        assertFalse(CloudRestorePolicy.restoreSucceeded(
                Collections.emptyList(), Collections.singletonList("账号配置")));
        assertFalse(CloudRestorePolicy.restoreSucceeded(null, null));
    }
}
