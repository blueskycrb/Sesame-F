package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SettingSavePolicyTest {

    @Test
    public void onlyNoChangesAndSavedCanLeave() {
        assertTrue(SettingSavePolicy.canLeave(SettingSavePolicy.Result.NO_CHANGES));
        assertTrue(SettingSavePolicy.canLeave(SettingSavePolicy.Result.SAVED));
        assertFalse(SettingSavePolicy.canLeave(SettingSavePolicy.Result.FAILED));
        assertFalse(SettingSavePolicy.canLeave(SettingSavePolicy.Result.BUSY));
    }

    @Test
    public void quietSaveRequiresPendingChangesAndNotFinishing() {
        assertTrue(SettingSavePolicy.quietSaveAllowed(false, true));
        assertFalse(SettingSavePolicy.quietSaveAllowed(true, true));
        assertFalse(SettingSavePolicy.quietSaveAllowed(false, false));
        assertFalse(SettingSavePolicy.quietSaveAllowed(true, false));
    }

    @Test
    public void onlySavedNotifiesHost() {
        assertTrue(SettingSavePolicy.shouldNotifyHost(SettingSavePolicy.Result.SAVED));
        assertFalse(SettingSavePolicy.shouldNotifyHost(SettingSavePolicy.Result.NO_CHANGES));
        assertFalse(SettingSavePolicy.shouldNotifyHost(SettingSavePolicy.Result.FAILED));
        assertFalse(SettingSavePolicy.shouldNotifyHost(SettingSavePolicy.Result.BUSY));
        assertTrue(SettingSavePolicy.isSaved(SettingSavePolicy.Result.SAVED));
        assertFalse(SettingSavePolicy.isSaved(SettingSavePolicy.Result.NO_CHANGES));
    }

    @Test
    public void textsAreStable() {
        assertEquals("保存成功！", SettingSavePolicy.successText());
        assertEquals("保存失败，改动未落盘", SettingSavePolicy.failureText());
        assertEquals("正在处理，请稍候", SettingSavePolicy.busyText());
    }
}
