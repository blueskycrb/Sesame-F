package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class FullBackupPolicyTest {

    @Test
    public void textsMatchBaselineWording() {
        assertEquals("没有找到备份文件", FullBackupPolicy.noBackupText());
        assertEquals("恢复失败，请检查备份文件", FullBackupPolicy.restoreFailedText());
        assertEquals("已恢复 3 个配置文件，正在重载", FullBackupPolicy.restoreDoneText(3));
        assertEquals(
                "已恢复 3 个配置文件，但支付宝未响应；请确认支付宝正在运行后重新恢复",
                FullBackupPolicy.restorePushFailedText(3)
        );
        assertEquals(
                "配置已还原到本机，但支付宝未响应；请确认支付宝正在运行后重新推送",
                FullBackupPolicy.remoteRestorePushFailedText()
        );
    }

    @Test
    public void restoreOutcomeDistinguishesFailureAndPushResult() {
        assertEquals(FullBackupPolicy.restoreFailedText(), FullBackupPolicy.restoreOutcome(0, true));
        assertEquals(FullBackupPolicy.restoreFailedText(), FullBackupPolicy.restoreOutcome(-1, true));
        assertEquals(FullBackupPolicy.restorePushFailedText(2), FullBackupPolicy.restoreOutcome(2, false));
        assertEquals(FullBackupPolicy.restoreDoneText(2), FullBackupPolicy.restoreOutcome(2, true));
    }
}
