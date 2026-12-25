package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ConfigDeletePolicyTest {

    @Test
    public void alwaysBacksUpBeforeDelete() {
        assertTrue(ConfigDeletePolicy.shouldBackupBeforeDelete());
    }

    @Test
    public void displayNameFallsBackInOrder() {
        assertEquals("张三", ConfigDeletePolicy.displayName(" 张三 ", "20880001"));
        assertEquals("20880001", ConfigDeletePolicy.displayName("", "20880001"));
        assertEquals("20880001", ConfigDeletePolicy.displayName(null, "20880001"));
        assertEquals("默认", ConfigDeletePolicy.displayName(null, null));
        assertEquals("默认", ConfigDeletePolicy.displayName("   ", ""));
    }

    @Test
    public void confirmTextMentionsNameAndBackup() {
        String text = ConfigDeletePolicy.confirmText("张三");
        assertTrue(text.contains("张三"));
        assertTrue(text.contains("备份"));
        assertEquals("已删除「张三」的配置（已备份）", ConfigDeletePolicy.deletedText("张三"));
        assertEquals("配置删除失败", ConfigDeletePolicy.deleteFailedText());
    }

    @Test
    public void globalModeClearedOnlyForRealUsers() {
        assertTrue(ConfigDeletePolicy.shouldClearGlobalMode("20880001"));
        assertFalse(ConfigDeletePolicy.shouldClearGlobalMode(""));
        assertFalse(ConfigDeletePolicy.shouldClearGlobalMode(null));
        assertFalse(ConfigDeletePolicy.shouldClearGlobalMode("global"));
    }

    @Test
    public void unloadOnlyWhenDeletingCurrentConfig() {
        assertTrue(ConfigDeletePolicy.shouldUnload("20880001", "20880001"));
        assertFalse(ConfigDeletePolicy.shouldUnload("20880002", "20880001"));
        assertFalse(ConfigDeletePolicy.shouldUnload(null, "20880001"));
        assertFalse(ConfigDeletePolicy.shouldUnload("20880001", null));
    }

    @Test
    public void notifyHostOnlyWhenDeleted() {
        assertTrue(ConfigDeletePolicy.shouldNotifyHost(true));
        assertFalse(ConfigDeletePolicy.shouldNotifyHost(false));
    }
}
