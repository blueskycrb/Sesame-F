package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class AutoBlackListSavePolicyTest {

    @Test
    public void isSavedFollowsWriteResult() {
        assertTrue(AutoBlackListSavePolicy.isSaved(true));
        assertFalse(AutoBlackListSavePolicy.isSaved(false));
    }

    @Test
    public void textsExplainConsequence() {
        assertTrue(AutoBlackListSavePolicy.confirmHitSaveFailedText().contains("计数"));
        assertTrue(AutoBlackListSavePolicy.sweepExpiredSaveFailedText().contains("解禁"));
        assertTrue(AutoBlackListSavePolicy.autoBlackSaveFailedText().contains("拉黑记录"));
        assertTrue(AutoBlackListSavePolicy.permanentSaveFailedText().contains("永久"));
    }

    @Test
    public void textsAreDistinct() {
        assertFalse(AutoBlackListSavePolicy.confirmHitSaveFailedText()
                .equals(AutoBlackListSavePolicy.sweepExpiredSaveFailedText()));
        assertFalse(AutoBlackListSavePolicy.autoBlackSaveFailedText()
                .equals(AutoBlackListSavePolicy.permanentSaveFailedText()));
        assertEquals("自动拉黑：拉黑记录未能写入词典，重启后该任务会再次尝试",
                AutoBlackListSavePolicy.autoBlackSaveFailedText());
    }
}
