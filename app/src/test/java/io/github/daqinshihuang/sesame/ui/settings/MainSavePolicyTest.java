package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MainSavePolicyTest {

    @Test
    public void failureToastCarriesItemName() {
        assertTrue(MainSavePolicy.failureToast().contains("保存失败"));
        assertEquals("「气泡提示」保存失败，请检查存储权限", MainSavePolicy.failureToast("气泡提示"));
        assertEquals(MainSavePolicy.failureToast(), MainSavePolicy.failureToast("  "));
        assertEquals(MainSavePolicy.failureToast(), MainSavePolicy.failureToast(null));
        assertTrue(MainSavePolicy.isSaved(true));
        assertFalse(MainSavePolicy.isSaved(false));
    }
}
