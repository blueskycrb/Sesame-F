package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class DozeWhitelistPolicyTest {

    @Test
    public void addCommandUsesDeviceIdleWhitelist() {
        String command = DozeWhitelistPolicy.addCommand("com.eg.android.AlipayGphone");
        // 电源白名单就是 deviceidle 白名单：root 通道必须加在同一个列表上，
        // 否则 isIgnoringBatteryOptimizations 仍为 false，等于没加
        assertTrue(command.contains("dumpsys deviceidle whitelist"));
        assertTrue(command.contains("+com.eg.android.AlipayGphone"));
    }

    @Test
    public void rootSuccessAndFallbackTextsDiffer() {
        assertTrue(DozeWhitelistPolicy.rootSuccessText().contains("root"));
        assertTrue(DozeWhitelistPolicy.fallbackText().contains("系统"));
        assertTrue(DozeWhitelistPolicy.alreadyText().contains("白名单"));
    }
}
