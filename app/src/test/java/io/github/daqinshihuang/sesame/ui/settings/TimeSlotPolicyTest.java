package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class TimeSlotPolicyTest {

    @Test
    public void normalizeDropsInvalidDeduplicatesAndSorts() {
        List<String> out = TimeSlotPolicy.normalize(Arrays.asList("1800", "bad", "8:00", "0800", "900"));
        assertEquals(Arrays.asList("0800", "0900", "1800"), out);
    }

    @Test
    public void normalizeHandlesNullAndEmpty() {
        assertTrue(TimeSlotPolicy.normalize(null).isEmpty());
        assertTrue(TimeSlotPolicy.normalize(Collections.<String>emptyList()).isEmpty());
    }

    @Test
    public void normalizeCapsAtMaxSlots() {
        List<String> raw = new ArrayList<>();
        for (int i = 0; i < 30; i++) raw.add(SettingTimeCodec.format(i));
        assertEquals(TimeSlotPolicy.MAX_SLOTS, TimeSlotPolicy.normalize(raw).size());
    }

    @Test
    public void addAppendsInSortedOrderWithNormalizedValue() {
        List<String> base = new ArrayList<>(Arrays.asList("0800", "1800"));
        List<String> out = TimeSlotPolicy.add(base, "9:00", TimeSlotPolicy.MAX_SLOTS);
        assertEquals(Arrays.asList("0800", "0900", "1800"), out);
        assertEquals(2, base.size());
    }

    @Test
    public void addReturnsSameInstanceForDuplicateInvalidOrFull() {
        List<String> base = new ArrayList<>(Arrays.asList("0800"));
        assertSame(base, TimeSlotPolicy.add(base, "8:00", TimeSlotPolicy.MAX_SLOTS));
        assertSame(base, TimeSlotPolicy.add(base, "oops", TimeSlotPolicy.MAX_SLOTS));
        List<String> full = new ArrayList<>(Arrays.asList("0800"));
        assertSame(full, TimeSlotPolicy.add(full, "0900", 1));
    }

    @Test
    public void addIgnoresNonPositiveMaxByUsingDefault() {
        List<String> base = new ArrayList<>();
        List<String> out = TimeSlotPolicy.add(base, "0800", 0);
        assertEquals(Collections.singletonList("0800"), out);
    }

    @Test
    public void removeAtBounds() {
        List<String> base = new ArrayList<>(Arrays.asList("0800", "0900"));
        assertSame(base, TimeSlotPolicy.removeAt(base, -1));
        assertSame(base, TimeSlotPolicy.removeAt(base, 2));
        assertNull(TimeSlotPolicy.removeAt(null, 0));
        assertEquals(Collections.singletonList("0900"), TimeSlotPolicy.removeAt(base, 0));
    }

    @Test
    public void windowValueRequiresBothEnds() {
        assertEquals("0800-1800", TimeSlotPolicy.windowValue("0800", "1800"));
        assertEquals("", TimeSlotPolicy.windowValue("0800", ""));
        assertEquals("", TimeSlotPolicy.windowValue("", "1800"));
        assertEquals("0800 - 1800", TimeSlotPolicy.windowSummary("0800", "1800", "未设置"));
        assertEquals("未设置", TimeSlotPolicy.windowSummary("", "", "未设置"));
        assertTrue(TimeFieldPolicy.looksLikeTimeRange("0700-0731"));
        assertEquals("0700-0731", TimeFieldPolicy.formatTime("7:00-7:31"));
    }
}
