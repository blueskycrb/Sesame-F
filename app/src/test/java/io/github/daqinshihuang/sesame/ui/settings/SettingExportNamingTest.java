package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SettingExportNamingTest {

    @Test
    public void sanitizeReplacesInvalidAndControlChars() {
        assertEquals("a_b_c______d", SettingExportNaming.sanitizeUserName("a/b:c*?\"<>|d"));
        assertEquals("abc_def", SettingExportNaming.sanitizeUserName("abc\ndef"));
        assertEquals("张三", SettingExportNaming.sanitizeUserName("  张三  "));
    }

    @Test
    public void sanitizeFallsBackToDefault() {
        assertEquals("默认", SettingExportNaming.sanitizeUserName(null));
        assertEquals("默认", SettingExportNaming.sanitizeUserName("   "));
        assertEquals("默认", SettingExportNaming.sanitizeUserName("////"));
    }

    @Test
    public void sanitizeCapsLength() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 80; i++) sb.append('x');
        String out = SettingExportNaming.sanitizeUserName(sb.toString());
        assertEquals(40, out.length());
    }

    @Test
    public void sequenceSuffixOnlyFromSecondExport() {
        assertEquals("", SettingExportNaming.sequenceSuffix(0));
        assertEquals("", SettingExportNaming.sequenceSuffix(-1));
        assertEquals("-1", SettingExportNaming.sequenceSuffix(1));
        assertEquals("-12", SettingExportNaming.sequenceSuffix(12));
    }

    @Test
    public void buildsFileNameMatchingBaselineLayout() {
        assertEquals("张三v1.2.3.1223-[42]-config_v2.json",
                SettingExportNaming.fileName("张三", "1.2.3", "1223", 0, "42"));
        assertEquals("默认v1.2.3.1223-1-[默认]-config_v2.json",
                SettingExportNaming.fileName("", "1.2.3", "1223", 1, null));
    }

    @Test
    public void staleKeysKeepsTodayAndRecentHistoryOnly() {
        List<String> keys = Arrays.asList("other", "sequence_1218", "sequence_1219",
                "sequence_1220", "sequence_1221", "sequence_1222", "sequence_1223");
        List<String> stale = SettingExportNaming.staleSequenceKeys(keys, "sequence_1223", 3);
        // 1223 是当天；其余降序 1222/1221/1220 保留，删 1219/1218
        assertEquals(Arrays.asList("sequence_1219", "sequence_1218"), stale);
    }

    @Test
    public void staleKeysNoopWhenWithinRetention() {
        List<String> keys = Arrays.asList("sequence_1222", "sequence_1223");
        assertTrue(SettingExportNaming.staleSequenceKeys(keys, "sequence_1223", 3).isEmpty());
        assertTrue(SettingExportNaming.staleSequenceKeys(Collections.<String>emptyList(), "sequence_1223", 3).isEmpty());
        assertTrue(SettingExportNaming.staleSequenceKeys(null, "sequence_1223", 3).isEmpty());
    }
}
