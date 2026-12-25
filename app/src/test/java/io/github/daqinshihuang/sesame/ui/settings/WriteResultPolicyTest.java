package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class WriteResultPolicyTest {

    @Test
    public void isSavedFollowsWriteResult() {
        assertTrue(WriteResultPolicy.isSaved(true));
        assertFalse(WriteResultPolicy.isSaved(false));
    }

    @Test
    public void failedTextNamesScene() {
        assertEquals("初始APP配置写盘失败，重启后可能回退", WriteResultPolicy.failedText("初始APP配置"));
        assertEquals("云备份共享令牌写盘失败，重启后可能回退", WriteResultPolicy.failedText(" 云备份共享令牌 "));
    }

    @Test
    public void failedTextFallsBackWhenSceneMissing() {
        assertEquals("数据写盘失败，重启后可能回退", WriteResultPolicy.failedText(null));
        assertEquals("数据写盘失败，重启后可能回退", WriteResultPolicy.failedText("   "));
    }
}
