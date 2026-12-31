package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ProcessExitPolicyTest {

    @Test
    public void keepsKnownReasonsReadable() {
        assertTrue(ProcessExitPolicy.reasonText(ProcessExitPolicy.REASON_LOW_MEMORY).contains("内存"));
        assertTrue(ProcessExitPolicy.reasonText(ProcessExitPolicy.REASON_FREEZER).contains("冻结"));
        assertTrue(ProcessExitPolicy.reasonText(ProcessExitPolicy.REASON_ANR).contains("无响应"));
        assertTrue(ProcessExitPolicy.reasonText(ProcessExitPolicy.REASON_USER_STOPPED).contains("强制停止"));
    }

    @Test
    public void unknownReasonKeepsRawCode() {
        // 新系统新增 reason 时要能看出原始码值，不能只写「原因未知」丢掉证据
        assertTrue(ProcessExitPolicy.reasonText(99).contains("99"));
    }

    @Test
    public void formatContainsTimeReasonAndDescription() {
        String line = ProcessExitPolicy.format(1_700_000_000_000L, ProcessExitPolicy.REASON_SIGNALED,
                "进程=com.eg.android.AlipayGphone", 100);
        assertTrue(line.startsWith("进程死因"));
        assertTrue(line.contains("被信号杀死"));
        assertTrue(line.contains("reason=2"));
        assertTrue(line.contains("com.eg.android.AlipayGphone"));
        // 时间用 MM-dd HH:mm，至少要有「月-日」
        assertTrue(line.matches(".*\\d{2}-\\d{2} \\d{2}:\\d{2}.*"));
    }

    @Test
    public void formatWorksWithoutDescription() {
        String line = ProcessExitPolicy.format(0L, ProcessExitPolicy.REASON_OTHER, null, 0);
        assertTrue(line.contains("其它原因"));
        assertTrue(line.endsWith("）"));
    }
}
