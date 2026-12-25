package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;

import org.junit.Test;

public class UpdateCheckPolicyTest {

    @Test
    public void staleResultsAndChannelSwitch() {
        assertFalse(UpdateCheckPolicy.isStale(1L, 1L));
        assertTrue(UpdateCheckPolicy.isStale(1L, 2L));

        assertTrue(UpdateCheckPolicy.shouldResetIgnored("stable", "beta"));
        assertFalse(UpdateCheckPolicy.shouldResetIgnored("stable", "stable"));
        assertFalse(UpdateCheckPolicy.shouldResetIgnored(null, "beta"));

        assertTrue(UpdateCheckPolicy.canClearStateOnChannelChange("IDLE"));
        assertTrue(UpdateCheckPolicy.canClearStateOnChannelChange("AVAILABLE"));
        assertFalse(UpdateCheckPolicy.canClearStateOnChannelChange("DOWNLOADING"));
        assertFalse(UpdateCheckPolicy.canClearStateOnChannelChange("VERIFYING"));
        assertFalse(UpdateCheckPolicy.canClearStateOnChannelChange("READY"));
        assertFalse(UpdateCheckPolicy.canClearStateOnChannelChange("INSTALL_LAUNCHED"));

        // 普通打开：AVAILABLE 沿用；重新检查：AVAILABLE 不沿用
        assertTrue(UpdateCheckPolicy.shouldReuseStateOnOpen("AVAILABLE", false));
        assertFalse(UpdateCheckPolicy.shouldReuseStateOnOpen("AVAILABLE", true));
        assertTrue(UpdateCheckPolicy.shouldReuseStateOnOpen("DOWNLOADING", true));
        assertTrue(UpdateCheckPolicy.shouldReuseStateOnOpen("ERROR_DOWNLOAD", false));
        assertFalse(UpdateCheckPolicy.shouldReuseStateOnOpen("IDLE", false));
        assertFalse(UpdateCheckPolicy.shouldReuseStateOnOpen("CHECKING", false));

        assertNull(UpdateCheckPolicy.lastCheckText(0L, "x"));
        assertTrue(UpdateCheckPolicy.lastCheckText(1_700_000_000_000L, "发现 v1.2.0").contains("发现 v1.2.0"));
        assertTrue(UpdateCheckPolicy.checkingText().contains("检查"));
    }

    @Test
    public void scheduleTimesNormalizeAndValidate() {
        assertEquals("0730", ScheduleTimesPolicy.normalizeToken("0730"));
        assertEquals("0730", ScheduleTimesPolicy.normalizeToken("7:30"));
        assertEquals("0730", ScheduleTimesPolicy.normalizeToken("7：30"));
        assertEquals("073015", ScheduleTimesPolicy.normalizeToken("7:30:15"));
        assertNull(ScheduleTimesPolicy.normalizeToken("7"));
        assertEquals("08", ScheduleTimesPolicy.normalizeToken("08"));
        assertEquals("235959", ScheduleTimesPolicy.normalizeToken("235959"));
        assertNull(ScheduleTimesPolicy.normalizeToken("2400"));
        assertNull(ScheduleTimesPolicy.normalizeToken("0860"));
        assertNull(ScheduleTimesPolicy.normalizeToken("25:00"));
        assertNull(ScheduleTimesPolicy.normalizeToken("7:5:3:1"));
        assertNull(ScheduleTimesPolicy.normalizeToken("abc"));

        assertEquals(Arrays.asList("0730", "2000"), ScheduleTimesPolicy.split("7:30, 2000 ,0730"));
        assertEquals(Arrays.asList("0800"), ScheduleTimesPolicy.split("0800,25:00"));

        assertEquals("请填写执行时间", ScheduleTimesPolicy.validate("  "));
        assertNull(ScheduleTimesPolicy.validate("7:30,2000"));
        assertTrue(ScheduleTimesPolicy.validate("0730,2500").contains("2500"));
        assertTrue(ScheduleTimesPolicy.validate("0730,2500").contains("HHmm"));
        assertEquals("0730,2000", ScheduleTimesPolicy.join(Arrays.asList("0730", "2000")));
    }
}
