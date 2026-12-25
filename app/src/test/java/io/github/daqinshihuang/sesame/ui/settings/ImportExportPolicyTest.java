package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ImportExportPolicyTest {

    @Test
    public void warnsImportOnlyWhenDirty() {
        assertTrue(ImportExportPolicy.shouldWarnImport(true));
        assertFalse(ImportExportPolicy.shouldWarnImport(false));
        assertTrue(ImportExportPolicy.importWarnText().contains("未保存"));
    }

    @Test
    public void savesBeforeExportOnlyWhenDirty() {
        assertTrue(ImportExportPolicy.shouldSaveBeforeExport(true));
        assertFalse(ImportExportPolicy.shouldSaveBeforeExport(false));
    }

    @Test
    public void cancelRollsBackReservedSequence() {
        assertTrue(ImportExportPolicy.shouldRollbackSequence(false));
        assertFalse(ImportExportPolicy.shouldRollbackSequence(true));
    }

    @Test
    public void rollbackNeverGoesNegative() {
        assertEquals(4, ImportExportPolicy.rollbackSequence(5));
        assertEquals(0, ImportExportPolicy.rollbackSequence(1));
        assertEquals(0, ImportExportPolicy.rollbackSequence(0));
        assertEquals(0, ImportExportPolicy.rollbackSequence(-3));
    }

    @Test
    public void deliveredFlagPassesThrough() {
        assertTrue(HostDeliveryPolicy.isDelivered(true));
        assertFalse(HostDeliveryPolicy.isDelivered(false));
        assertTrue(HostDeliveryPolicy.unpairedHint().contains("支付宝"));
        assertTrue(HostDeliveryPolicy.restartNotSentHint().contains("未响应"));
    }
}
