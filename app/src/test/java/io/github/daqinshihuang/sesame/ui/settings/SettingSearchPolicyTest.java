package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class SettingSearchPolicyTest {

    @Test
    public void normalizeTrimsAndCollapsesWhitespace() {
        assertEquals("森林 时间", SettingSearchPolicy.normalizeQuery("  森林\t\u3000时间  "));
        assertEquals("a b", SettingSearchPolicy.normalizeQuery("\uFEFFa   b"));
        assertEquals("", SettingSearchPolicy.normalizeQuery(null));
        assertEquals("", SettingSearchPolicy.normalizeQuery("   "));
    }

    @Test
    public void limitReturnsSameListWhenNotTruncated() {
        List<String> all = new ArrayList<>();
        all.add("a");
        all.add("b");
        assertSame(all, SettingSearchPolicy.limit(all, 5));
    }

    @Test
    public void limitTruncatesToMax() {
        List<Integer> all = new ArrayList<>();
        for (int i = 0; i < 100; i++) all.add(i);
        List<Integer> out = SettingSearchPolicy.limit(all, SettingSearchPolicy.MAX_RESULTS);
        assertEquals(SettingSearchPolicy.MAX_RESULTS, out.size());
        assertEquals(Integer.valueOf(0), out.get(0));
        assertEquals(all, new ArrayList<>(all));
    }

    @Test
    public void limitHandlesNullAndNonPositiveMax() {
        assertTrue(SettingSearchPolicy.limit(null, 10).isEmpty());
        List<String> all = Collections.nCopies(SettingSearchPolicy.MAX_RESULTS + 1, "x");
        assertEquals(SettingSearchPolicy.MAX_RESULTS, SettingSearchPolicy.limit(all, 0).size());
    }

    @Test
    public void truncatedHint() {
        assertFalse(SettingSearchPolicy.isTruncated(10, 10));
        assertTrue(SettingSearchPolicy.isTruncated(11, 10));
        assertEquals("", SettingSearchPolicy.truncatedHint(10, 10));
        assertEquals("共 11 项，仅显示前 10 项，请补充关键字缩小范围",
                SettingSearchPolicy.truncatedHint(11, 10));
    }
}
