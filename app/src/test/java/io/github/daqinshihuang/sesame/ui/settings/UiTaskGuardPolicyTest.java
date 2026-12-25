package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class UiTaskGuardPolicyTest {

    @Test
    public void aliveAndNotEndingDeliversUi() {
        assertTrue(UiTaskGuardPolicy.shouldDeliverUi(true, false, false));
    }

    @Test
    public void destroyedOrFinishingBlocksUi() {
        assertFalse(UiTaskGuardPolicy.shouldDeliverUi(false, false, false));
        assertFalse(UiTaskGuardPolicy.shouldDeliverUi(true, true, false));
        assertFalse(UiTaskGuardPolicy.shouldDeliverUi(true, false, true));
        assertFalse(UiTaskGuardPolicy.shouldDeliverUi(true, true, true));
        assertFalse(UiTaskGuardPolicy.shouldDeliverUi(false, true, true));
    }

    @Test
    public void failureTextsMatchBaselineWording() {
        assertEquals("导出失败！", UiTaskGuardPolicy.exportFailedText());
        assertEquals("导入失败！", UiTaskGuardPolicy.importFailedText());
        assertEquals("导入后加载配置失败", UiTaskGuardPolicy.importReloadFailedText());
    }
}
