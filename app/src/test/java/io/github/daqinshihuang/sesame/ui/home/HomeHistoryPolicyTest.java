package io.github.daqinshihuang.sesame.ui.home;

import org.junit.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class HomeHistoryPolicyTest {

    @Test
    public void parseRowValid() {
        assertArrayEquals(new int[]{30, 12, 5, 3}, HomeHistoryPolicy.parseRow("30,12,5,3"));
    }

    @Test
    public void parseRowTrimsSpaces() {
        assertArrayEquals(new int[]{30, 12, 5, 3}, HomeHistoryPolicy.parseRow(" 30 , 12 , 5 , 3 "));
    }

    @Test
    public void parseRowClampsNegativesToZero() {
        assertArrayEquals(new int[]{0, 2, 0, 4}, HomeHistoryPolicy.parseRow("-5,2,-1,4"));
    }

    @Test
    public void parseRowRejectsMalformed() {
        assertNull(HomeHistoryPolicy.parseRow(null));
        assertNull(HomeHistoryPolicy.parseRow(""));
        assertNull(HomeHistoryPolicy.parseRow("   "));
        assertNull(HomeHistoryPolicy.parseRow("1,2,3"));
        assertNull(HomeHistoryPolicy.parseRow("1,2,3,4,5"));
        assertNull(HomeHistoryPolicy.parseRow("1,x,3,4"));
        assertNull(HomeHistoryPolicy.parseRow("1,,3,4"));
        assertNull(HomeHistoryPolicy.parseRow("1,2,3,"));
    }

    @Test
    public void encodeRowFormatsFourValues() {
        assertEquals("30,12,5,3", HomeHistoryPolicy.encodeRow(new int[]{30, 12, 5, 3}));
    }

    @Test
    public void encodeRowHandlesNullShortAndNegative() {
        assertEquals("0,0,0,0", HomeHistoryPolicy.encodeRow(null));
        assertEquals("7,0,0,0", HomeHistoryPolicy.encodeRow(new int[]{7}));
        assertEquals("0,0,0,9", HomeHistoryPolicy.encodeRow(new int[]{-1, -2, -3, 9}));
    }

    @Test
    public void encodeParseRoundTrip() {
        int[] row = new int[]{123, 45, 6, 78};
        assertArrayEquals(row, HomeHistoryPolicy.parseRow(HomeHistoryPolicy.encodeRow(row)));
    }

    @Test
    public void staleKeysRemovesDatesOlderThanKeepDays() {
        LocalDate today = LocalDate.of(2026, 12, 23);
        List<String> keys = Arrays.asList(
                "2025-12-22", // 早于 2025-12-23 → 删
                "2025-12-23", // 正好边界，不删
                "2026-01-01",
                "2026-12-23",
                "not-a-date",
                "2025-13-40");
        List<String> stale = HomeHistoryPolicy.staleKeys(keys, today, 365);
        assertEquals(Collections.singletonList("2025-12-22"), stale);
    }

    @Test
    public void staleKeysZeroKeepDaysRemovesBeforeTodayOnly() {
        LocalDate today = LocalDate.of(2026, 12, 23);
        List<String> keys = Arrays.asList("2026-12-22", "2026-12-23", "2026-12-24");
        assertEquals(Collections.singletonList("2026-12-22"),
                HomeHistoryPolicy.staleKeys(keys, today, 0));
    }

    @Test
    public void staleKeysHandlesNullInputs() {
        assertTrue(HomeHistoryPolicy.staleKeys(null, LocalDate.of(2026, 12, 23), 365).isEmpty());
        assertTrue(HomeHistoryPolicy.staleKeys(Arrays.asList("2025-01-01"), null, 365).isEmpty());
        assertTrue(HomeHistoryPolicy.staleKeys(Arrays.asList((String) null, "2025-01-01"),
                LocalDate.of(2026, 12, 23), 365).size() == 1);
    }

    @Test
    public void distinctUidsFiltersBlankAndKeepsOrder() {
        List<String> out = HomeHistoryPolicy.distinctUids(
                Arrays.asList("b", null, "a", " ", "", "b", "c", "a"));
        assertEquals(Arrays.asList("b", "a", "c"), out);
    }

    @Test
    public void distinctUidsNullInputReturnsEmpty() {
        assertTrue(HomeHistoryPolicy.distinctUids(null).isEmpty());
    }

    @Test
    public void aggregateDaysSumsKnownValuesPerDate() {
        Map<String, int[]> a = new HashMap<>();
        a.put("2026-12-20", new int[]{10, 5});
        a.put("2026-12-21", new int[]{3, -1});
        Map<String, int[]> b = new HashMap<>();
        b.put("2026-12-20", new int[]{20, -1});
        b.put("2026-12-21", new int[]{4, 8});
        Map<String, int[]> out = HomeHistoryPolicy.aggregateDays(Arrays.asList(a, b));
        assertArrayEquals(new int[]{30, 5}, out.get("2026-12-20"));
        assertArrayEquals(new int[]{7, 8}, out.get("2026-12-21"));
    }

    @Test
    public void aggregateDaysSkipsDatesUnknownEverywhere() {
        Map<String, int[]> a = new HashMap<>();
        a.put("2026-12-20", new int[]{-1, -1});
        Map<String, int[]> out = HomeHistoryPolicy.aggregateDays(Collections.singletonList(a));
        assertTrue(out.isEmpty());
    }

    @Test
    public void aggregateDaysIgnoresNullMapsAndMalformedRows() {
        Map<String, int[]> a = new HashMap<>();
        a.put(null, new int[]{1, 1});
        a.put("bad", new int[]{5});
        a.put("ok", new int[]{2, 3});
        List<Map<String, int[]>> inputs = new ArrayList<>();
        inputs.add(null);
        inputs.add(a);
        Map<String, int[]> out = HomeHistoryPolicy.aggregateDays(inputs);
        assertArrayEquals(new int[]{2, 3}, out.get("ok"));
        assertEquals(1, out.size());
    }

    @Test
    public void aggregateDaysNullInputReturnsEmpty() {
        assertTrue(HomeHistoryPolicy.aggregateDays(null).isEmpty());
    }

    @Test
    public void aggregateDaysSaturatesOverflow() {
        Map<String, int[]> a = new HashMap<>();
        a.put("d", new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE});
        Map<String, int[]> out = HomeHistoryPolicy.aggregateDays(Arrays.asList(a, a));
        assertArrayEquals(new int[]{Integer.MAX_VALUE, Integer.MAX_VALUE}, out.get("d"));
    }

    @Test
    public void withTodayOverridesCollectedAndKeepsKnownFertilizer() {
        Map<String, int[]> days = new HashMap<>();
        days.put("2026-12-23", new int[]{10, 20});
        days.put("2026-12-22", new int[]{1, 2});
        Map<String, int[]> out = HomeHistoryPolicy.withToday(days, "2026-12-23", 30, 99);
        assertArrayEquals(new int[]{30, 20}, out.get("2026-12-23"));
        assertArrayEquals(new int[]{1, 2}, out.get("2026-12-22"));
        // 入参不被修改
        assertArrayEquals(new int[]{10, 20}, days.get("2026-12-23"));
    }

    @Test
    public void withTodayAppliesFallbackWhenFertilizerUnknown() {
        Map<String, int[]> days = new HashMap<>();
        days.put("2026-12-23", new int[]{10, -1});
        Map<String, int[]> out = HomeHistoryPolicy.withToday(days, "2026-12-23", 30, 7);
        assertArrayEquals(new int[]{30, 7}, out.get("2026-12-23"));
    }

    @Test
    public void withTodayKeepsZeroFertilizerAsKnown() {
        Map<String, int[]> days = new HashMap<>();
        days.put("2026-12-23", new int[]{10, 0});
        Map<String, int[]> out = HomeHistoryPolicy.withToday(days, "2026-12-23", 30, 5);
        assertArrayEquals(new int[]{30, 0}, out.get("2026-12-23"));
    }

    @Test
    public void withTodayAddsDateWhenMissing() {
        Map<String, int[]> days = new HashMap<>();
        Map<String, int[]> noFallback = HomeHistoryPolicy.withToday(days, "2026-12-23", 12, null);
        assertArrayEquals(new int[]{12, -1}, noFallback.get("2026-12-23"));
        Map<String, int[]> withFallback = HomeHistoryPolicy.withToday(days, "2026-12-23", 12, 6);
        assertArrayEquals(new int[]{12, 6}, withFallback.get("2026-12-23"));
        assertTrue(days.isEmpty());
    }

    @Test
    public void withTodayClampsNegativeCollectedAndHandlesNullDaysAndKey() {
        Map<String, int[]> out = HomeHistoryPolicy.withToday(null, "2026-12-23", -5, null);
        assertArrayEquals(new int[]{0, -1}, out.get("2026-12-23"));
        assertTrue(HomeHistoryPolicy.withToday(null, null, 5, 1).isEmpty());
    }

    @Test
    public void mergeEarnedSumsPositiveValuesOnly() {
        Map<String, Integer> a = new HashMap<>();
        a.put("2026-12-22", 10);
        a.put("2026-12-23", 5);
        Map<String, Integer> b = new HashMap<>();
        b.put("2026-12-22", 7);
        b.put("2026-12-23", 0);
        b.put("2026-12-21", -3);
        Map<String, Integer> out = HomeHistoryPolicy.mergeEarned(Arrays.asList(a, b, null));
        assertEquals(Integer.valueOf(17), out.get("2026-12-22"));
        assertEquals(Integer.valueOf(5), out.get("2026-12-23"));
        assertNull(out.get("2026-12-21"));
    }

    @Test
    public void mergeEarnedNullAndSaturates() {
        assertTrue(HomeHistoryPolicy.mergeEarned(null).isEmpty());
        Map<String, Integer> a = new HashMap<>();
        a.put("d", Integer.MAX_VALUE);
        Map<String, Integer> b = new HashMap<>();
        b.put("d", 100);
        assertEquals(Integer.valueOf(Integer.MAX_VALUE),
                HomeHistoryPolicy.mergeEarned(Arrays.asList(a, b)).get("d"));
    }

    @Test
    public void sumKnownSemantics() {
        assertNull(HomeHistoryPolicy.sumKnown(null, null));
        assertNull(HomeHistoryPolicy.sumKnown(null, -1));
        assertEquals(Integer.valueOf(5), HomeHistoryPolicy.sumKnown(null, 5));
        assertEquals(Integer.valueOf(3), HomeHistoryPolicy.sumKnown(3, null));
        assertEquals(Integer.valueOf(3), HomeHistoryPolicy.sumKnown(3, -1));
        assertEquals(Integer.valueOf(7), HomeHistoryPolicy.sumKnown(3, 4));
        assertEquals(Integer.valueOf(Integer.MAX_VALUE),
                HomeHistoryPolicy.sumKnown(Integer.MAX_VALUE, 1));
    }
}
