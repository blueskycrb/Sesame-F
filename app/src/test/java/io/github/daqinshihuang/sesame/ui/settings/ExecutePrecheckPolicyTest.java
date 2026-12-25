package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ExecutePrecheckPolicyTest {

    @Test
    public void busyBlocksExecute() {
        assertEquals(ExecutePrecheckPolicy.Decision.BLOCK_BUSY,
                ExecutePrecheckPolicy.decide(false, true));
        assertEquals(ExecutePrecheckPolicy.Decision.BLOCK_BUSY,
                ExecutePrecheckPolicy.decide(true, true));
    }

    @Test
    public void changedConfigSavesFirst() {
        assertEquals(ExecutePrecheckPolicy.Decision.SAVE_FIRST,
                ExecutePrecheckPolicy.decide(true, false));
    }

    @Test
    public void cleanConfigExecutesDirectly() {
        assertEquals(ExecutePrecheckPolicy.Decision.EXECUTE,
                ExecutePrecheckPolicy.decide(false, false));
        assertEquals("改动保存失败，已取消执行",
                ExecutePrecheckPolicy.saveBlockedMessage());
    }
}
