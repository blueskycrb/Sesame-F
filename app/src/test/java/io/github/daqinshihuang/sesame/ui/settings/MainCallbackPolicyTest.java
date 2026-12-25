package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MainCallbackPolicyTest {

    @Test
    public void shouldDeliverUiRequiresAliveAndActive() {
        assertTrue(MainCallbackPolicy.shouldDeliverUi(true, false, false));
        assertFalse(MainCallbackPolicy.shouldDeliverUi(false, false, false));
        assertFalse(MainCallbackPolicy.shouldDeliverUi(true, true, false));
        assertFalse(MainCallbackPolicy.shouldDeliverUi(true, false, true));
        assertFalse(MainCallbackPolicy.shouldDeliverUi(false, true, true));
    }

    @Test
    public void shouldDeliverProbeRequiresCurrentGenerationAndAlive() {
        assertTrue(MainCallbackPolicy.shouldDeliverProbe(3, 3, true, false, false));
        assertFalse(MainCallbackPolicy.shouldDeliverProbe(2, 3, true, false, false));
        assertFalse(MainCallbackPolicy.shouldDeliverProbe(3, 3, false, false, false));
        assertFalse(MainCallbackPolicy.shouldDeliverProbe(3, 3, true, true, false));
        assertFalse(MainCallbackPolicy.shouldDeliverProbe(3, 3, true, false, true));
    }

    @Test
    public void delegatesToUiTaskGuardPolicy() {
        assertTrue(UiTaskGuardPolicy.shouldDeliverUi(true, false, false)
                == MainCallbackPolicy.shouldDeliverUi(true, false, false));
        assertFalse(UiTaskGuardPolicy.shouldDeliverUi(true, true, false)
                == MainCallbackPolicy.shouldDeliverUi(true, false, false));
    }
}
