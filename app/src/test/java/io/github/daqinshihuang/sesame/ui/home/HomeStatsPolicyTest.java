package io.github.daqinshihuang.sesame.ui.home;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class HomeStatsPolicyTest {
    @Test public void loginFirstThenSummary() {
        List<String> ids = Arrays.asList("11", "22", "33");
        assertEquals(Arrays.asList("22", null, "11", "33"), HomeStatsPolicy.pageOrder(ids, "22"));
        assertEquals(Arrays.asList("33", null, "11", "22"), HomeStatsPolicy.pageOrder(ids, "33"));
    }

    @Test public void accountWithoutStatsGetsOwnPage() {
        assertEquals(Arrays.asList("44", null), HomeStatsPolicy.pageOrder(Collections.emptyList(), "44"));
    }

    @Test public void unknownLoginFallsBackToSummary() {
        for (String id : Arrays.asList(null, "", "../bad")) {
            assertEquals(Arrays.asList(null, "11"), HomeStatsPolicy.pageOrder(Collections.singletonList("11"), id));
        }
    }


    @Test
    public void saturatingAddNormal() {
        assertEquals(5, HomeStatsPolicy.saturatingAdd(2, 3));
        assertEquals(-1, HomeStatsPolicy.saturatingAdd(-3, 2));
        assertEquals(0, HomeStatsPolicy.saturatingAdd(0, 0));
    }

    @Test
    public void saturatingAddPositiveOverflowClampsToMax() {
        assertEquals(Integer.MAX_VALUE, HomeStatsPolicy.saturatingAdd(Integer.MAX_VALUE, 1));
        assertEquals(Integer.MAX_VALUE, HomeStatsPolicy.saturatingAdd(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }

    @Test
    public void saturatingAddNegativeOverflowClampsToMin() {
        assertEquals(Integer.MIN_VALUE, HomeStatsPolicy.saturatingAdd(Integer.MIN_VALUE, -1));
        assertEquals(Integer.MIN_VALUE, HomeStatsPolicy.saturatingAdd(Integer.MIN_VALUE, Integer.MIN_VALUE));
    }

    @Test
    public void saturatingAddMaxPlusMinIsMinusOne() {
        assertEquals(-1, HomeStatsPolicy.saturatingAdd(Integer.MAX_VALUE, Integer.MIN_VALUE));
    }

    @Test
    public void sortUidsByOrderThenSerialThenUid() {
        Map<String, Integer> order = new HashMap<>();
        order.put("a", 2);
        order.put("b", 0);
        order.put("c", 1);
        Map<String, Integer> serials = new HashMap<>();
        serials.put("a", 3);
        serials.put("b", 2);
        serials.put("c", 1);
        List<String> sorted = HomeStatsPolicy.sortUids(Arrays.asList("a", "b", "c"), order, serials);
        assertEquals(Arrays.asList("b", "c", "a"), sorted);
    }

    @Test
    public void sortUidsUsesSerialWhenOrderMissing() {
        Map<String, Integer> serials = new HashMap<>();
        serials.put("u2", 2);
        serials.put("u1", 1);
        serials.put("u3", 3);
        List<String> sorted = HomeStatsPolicy.sortUids(Arrays.asList("u2", "u3", "u1"), null, serials);
        assertEquals(Arrays.asList("u1", "u2", "u3"), sorted);
    }

    @Test
    public void sortUidsUsesUidWhenBothMissing() {
        List<String> sorted = HomeStatsPolicy.sortUids(Arrays.asList("b", "a", "c"),
                Collections.<String, Integer>emptyMap(), Collections.<String, Integer>emptyMap());
        assertEquals(Arrays.asList("a", "b", "c"), sorted);
    }

    @Test
    public void sortUidsTreatsNegativeOrderAndNonPositiveSerialAsMissing() {
        Map<String, Integer> order = new HashMap<>();
        order.put("x", -1);
        order.put("y", 0);
        Map<String, Integer> serials = new HashMap<>();
        serials.put("x", 0);
        serials.put("y", 5);
        // y 有合法 order 0 排前；x 的 -1 视为缺失，落到后面
        assertEquals(Arrays.asList("y", "x"),
                HomeStatsPolicy.sortUids(Arrays.asList("x", "y"), order, serials));
    }

    @Test
    public void sortUidsFiltersNullAndBlank() {
        List<String> sorted = HomeStatsPolicy.sortUids(
                Arrays.asList("b", null, "  ", "", "a"), null, null);
        assertEquals(Arrays.asList("a", "b"), sorted);
    }

    @Test
    public void sortUidsNullInputReturnsEmpty() {
        assertTrue(HomeStatsPolicy.sortUids(null, null, null).isEmpty());
    }

    @Test
    public void pageLabelDisplayNameWithSerial() {
        assertEquals("小明 · 账号2",
                HomeStatsPolicy.pageLabel(" 小明 ", "138****0000", 2, null));
    }

    @Test
    public void pageLabelFallsBackToMaskedName() {
        assertEquals("138****1234 · 账号1",
                HomeStatsPolicy.pageLabel("", "138****1234", 1, null));
        assertEquals("138****1234 · 账号1",
                HomeStatsPolicy.pageLabel(null, " 138****1234 ", 1, null));
    }

    @Test
    public void pageLabelBlankNamesUsesSerial() {
        assertEquals("账号3", HomeStatsPolicy.pageLabel("", null, 3, null));
        assertEquals("账号3", HomeStatsPolicy.pageLabel(null, "  ", 3, null));
    }

    @Test
    public void pageLabelNameEqualsSerialShowsSerialOnce() {
        assertEquals("账号4", HomeStatsPolicy.pageLabel("账号4", "mask", 4, null));
    }

    @Test
    public void pageLabelNoSerialKeepsNameOrFallsBack() {
        assertEquals("小明", HomeStatsPolicy.pageLabel("小明", null, 0, null));
        assertEquals("账号", HomeStatsPolicy.pageLabel("", "", -1, null));
    }

    @Test
    public void pageLabelTruncatesLongName() {
        String longName = "一二三四五六七八九十一二三四五六七八九十";
        String label = HomeStatsPolicy.pageLabel(longName, null, 1, null);
        assertEquals("一二三四五六七八九十一二三四五六… · 账号1", label);
    }

    @Test
    public void pageLabelDedupesWhenUsedLabelsCollide() {
        Set<String> used = new HashSet<>();
        assertEquals("小明 · 账号1", HomeStatsPolicy.pageLabel("小明", null, 1, used));
        assertEquals("小明 · 账号1 (2)", HomeStatsPolicy.pageLabel("小明", null, 1, used));
        assertEquals("小明 · 账号1 (3)", HomeStatsPolicy.pageLabel("小明", null, 1, used));
        assertEquals(3, used.size());
    }

    @Test
    public void pageLabelWithoutUsedSetDoesNotThrowOrDedupe() {
        assertEquals("小明 · 账号1", HomeStatsPolicy.pageLabel("小明", null, 1, null));
        assertEquals("小明 · 账号1", HomeStatsPolicy.pageLabel("小明", null, 1, null));
    }

    @Test
    public void cleanNameCollapsesWhitespaceAndStripsControls() {
        assertEquals("小 明", HomeStatsPolicy.cleanName(" 小\n明\t"));
        assertEquals("小明", HomeStatsPolicy.cleanName(" 小\u0001明\t"));
        assertEquals("a b c", HomeStatsPolicy.cleanName("  a \t b  c  "));
        assertEquals("", HomeStatsPolicy.cleanName(null));
        assertEquals("", HomeStatsPolicy.cleanName(" \u0001 "));
    }

    @Test
    public void newUsedLabelsReturnsFreshSetEachCall() {
        Set<String> a = HomeStatsPolicy.newUsedLabels();
        Set<String> b = HomeStatsPolicy.newUsedLabels();
        a.add("x");
        assertTrue(!a.isEmpty());
        assertTrue(b.isEmpty());
    }
}
