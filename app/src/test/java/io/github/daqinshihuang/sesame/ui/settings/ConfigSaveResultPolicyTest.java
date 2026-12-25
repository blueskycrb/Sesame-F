package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ConfigSaveResultPolicyTest {

    @Test
    public void isSavedTreatsOnlyTrueAsSuccess() {
        assertTrue(ConfigSaveResultPolicy.isSaved(Boolean.TRUE));
        assertFalse(ConfigSaveResultPolicy.isSaved(Boolean.FALSE));
        assertFalse(ConfigSaveResultPolicy.isSaved(null));
    }

    @Test
    public void failureMessagesMentionStorageCheck() {
        String[] texts = {
            ConfigSaveResultPolicy.switchSaveFailedText(),
            ConfigSaveResultPolicy.friendCleanupSaveFailedText(),
            ConfigSaveResultPolicy.wateredListSaveFailedText(),
            ConfigSaveResultPolicy.expiredBlacklistSaveFailedText(),
            ConfigSaveResultPolicy.releasedDefaultsSaveFailedText()
        };
        for (String text : texts) {
            assertTrue("失败文案应提示检查存储空间：" + text, text.contains("请检查存储空间"));
        }
        assertEquals("切号前保存配置失败，请检查存储空间",
                ConfigSaveResultPolicy.switchSaveFailedText());
    }
}
