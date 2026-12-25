package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SettingExitPolicyTest {

    @Test
    public void busyAlwaysBlocksEvenWithoutChanges() {
        assertEquals(SettingExitPolicy.Action.BLOCK_BUSY,
                SettingExitPolicy.decide(false, true));
        assertEquals(SettingExitPolicy.Action.BLOCK_BUSY,
                SettingExitPolicy.decide(true, true));
        assertTrue(SettingExitPolicy.blocked(true));
    }

    @Test
    public void idleDecidesByPendingChanges() {
        assertEquals(SettingExitPolicy.Action.LEAVE,
                SettingExitPolicy.decide(false, false));
        assertEquals(SettingExitPolicy.Action.SAVE_THEN_LEAVE,
                SettingExitPolicy.decide(true, false));
        assertFalse(SettingExitPolicy.blocked(false));
    }

    @Test
    public void busyMessageMentionsIO() {
        assertEquals("正在导入或导出，请稍候再退出", SettingExitPolicy.busyMessage());
    }
}
