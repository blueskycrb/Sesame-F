package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;

import org.junit.Test;

public class AlipayRestartPolicyTest {

    @Test
    public void rootShellCandidatesStartWithSystemSu() {
        List<String> candidates = AlipayRestartPolicy.rootShellCandidates();
        assertTrue(candidates.size() >= 3);
        assertTrue(candidates.contains("/system/bin/su"));
        // KernelSU / Magisk 的 su 不在 /system/bin 下，必须一并尝试
        assertTrue(candidates.contains("/data/adb/ksu/bin/su"));
    }

    @Test
    public void onlyUidZeroCountsAsRoot() {
        assertTrue(AlipayRestartPolicy.isRootIdentity("uid=0(root) gid=0(root)"));
        assertFalse(AlipayRestartPolicy.isRootIdentity("uid=10234(u0_a234) gid=10234"));
        assertFalse(AlipayRestartPolicy.isRootIdentity(""));
        assertFalse(AlipayRestartPolicy.isRootIdentity(null));
    }

    @Test
    public void commandStopsThenStarts() {
        String cmd = AlipayRestartPolicy.forceStopStartCommand(
                "com.eg.android.AlipayGphone", "com.eg.android.AlipayGphone/.AlipayLogin");
        assertTrue(cmd.contains("am force-stop com.eg.android.AlipayGphone"));
        assertTrue(cmd.contains("sleep 1.5"));
        assertTrue(cmd.contains("am start -n com.eg.android.AlipayGphone/.AlipayLogin"));
    }

    @Test
    public void resultTextKeepsRootAndFallbackApart() {
        assertTrue(AlipayRestartPolicy.resultText(true, true).contains("强制重启"));
        assertTrue(AlipayRestartPolicy.resultText(true, false).contains("模块重载"));
        assertTrue(AlipayRestartPolicy.resultText(false, false).contains("手动打开"));
    }
}
