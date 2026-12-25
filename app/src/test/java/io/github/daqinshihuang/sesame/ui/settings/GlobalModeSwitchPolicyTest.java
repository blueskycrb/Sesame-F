package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GlobalModeSwitchPolicyTest {

    @Test
    public void busyBlocksSwitch() {
        assertEquals(GlobalModeSwitchPolicy.Decision.BLOCK_BUSY,
                GlobalModeSwitchPolicy.decide(true, true));
        assertEquals(GlobalModeSwitchPolicy.Decision.BLOCK_BUSY,
                GlobalModeSwitchPolicy.decide(false, true));
    }

    @Test
    public void pendingChangesSavedBeforeSwitch() {
        assertEquals(GlobalModeSwitchPolicy.Decision.SAVE_FIRST,
                GlobalModeSwitchPolicy.decide(true, false));
    }

    @Test
    public void cleanStateSwitchesDirectly() {
        assertEquals(GlobalModeSwitchPolicy.Decision.SWITCH_NOW,
                GlobalModeSwitchPolicy.decide(false, false));
    }

    @Test
    public void textsAreReadable() {
        assertTrue(GlobalModeSwitchPolicy.pendingSaveFailedText().contains("未切换"));
        assertTrue(GlobalModeSwitchPolicy.switchFailedText().contains("未切换"));
        assertEquals("已切换为全局配置", GlobalModeSwitchPolicy.switchedText(true));
        assertEquals("已切换为账号配置", GlobalModeSwitchPolicy.switchedText(false));
        assertFalse(GlobalModeSwitchPolicy.switchedText(true).contains("账号"));
    }
}
