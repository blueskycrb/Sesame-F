package io.github.daqinshihuang.sesame.data;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/**
 * 切号锁定时段的文本归一化：用户可能输入 2200-0600、22:00-06:00、22-6，
 * 统一存成 HHmm-HHmm；非法输入必须归一成空串（等价于不限时段），不能把切号锁死。
 */
public class AccountSwitchLockWindowTest {

    @Test
    public void normalizesCommonFormats() {
        assertEquals("2200-0600", AccountSwitchConfig.normalizeLockWindow("2200-0600"));
        assertEquals("2200-0600", AccountSwitchConfig.normalizeLockWindow("22:00-06:00"));
        assertEquals("2200-0600", AccountSwitchConfig.normalizeLockWindow(" 2200 - 0600 "));
        assertEquals("2200-0600", AccountSwitchConfig.normalizeLockWindow("2200~0600"));
        assertEquals("2200-0600", AccountSwitchConfig.normalizeLockWindow("22-6"));
        assertEquals("0930-1200", AccountSwitchConfig.normalizeLockWindow("930-1200"));
    }

    @Test
    public void invalidInputFallsBackToNoLimit() {
        assertEquals("", AccountSwitchConfig.normalizeLockWindow(null));
        assertEquals("", AccountSwitchConfig.normalizeLockWindow(""));
        assertEquals("", AccountSwitchConfig.normalizeLockWindow("2200"));
        assertEquals("", AccountSwitchConfig.normalizeLockWindow("2500-0600"));
        assertEquals("", AccountSwitchConfig.normalizeLockWindow("2200-0660"));
        assertEquals("", AccountSwitchConfig.normalizeLockWindow("ab-cd"));
    }
}
