package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class BlacklistResetPolicyTest {

    @Test
    public void shouldResetOnMissingOrDueSchedule() {
        assertTrue(BlacklistResetPolicy.shouldReset(0L, 1_000L));
        assertTrue(BlacklistResetPolicy.shouldReset(-1L, 1_000L));
        assertTrue(BlacklistResetPolicy.shouldReset(1_000L, 1_000L));
        assertTrue(BlacklistResetPolicy.shouldReset(1_000L, 1_001L));
        assertFalse(BlacklistResetPolicy.shouldReset(1_000L, 999L));
    }

    @Test
    public void messagesMatchBaselineWording() {
        assertEquals("下次黑名单重置时间：明日 00:00",
                BlacklistResetPolicy.recordSuccessText("明日 00:00"));
        assertEquals("黑名单重置排期写入失败，将在下次检查时重试",
                BlacklistResetPolicy.saveFailedText());
    }
}
