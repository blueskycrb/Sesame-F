package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class FieldPoliciesTest {

    @Test
    public void emptyActionPolicyMatchesLegacyDialog() {
        assertTrue(FieldActionPolicy.hasAction(true));
        assertFalse(FieldActionPolicy.hasAction(false));
        assertEquals("警告", FieldActionPolicy.confirmTitle());
        assertEquals("确认执行该操作？", FieldActionPolicy.confirmText());
        assertEquals("无配置项", FieldActionPolicy.noActionText());
    }

    @Test
    public void readTextUrlNormalization() {
        assertTrue(ReadTextPolicy.isUrl("URL_TEXT", "example.com/a"));
        assertFalse(ReadTextPolicy.isUrl("READ_TEXT", "example.com/a"));
        assertFalse(ReadTextPolicy.isUrl("URL_TEXT", "   "));
        assertEquals("https://example.com/a", ReadTextPolicy.normalizeUrl("example.com/a"));
        assertEquals("HTTP://example.com", ReadTextPolicy.normalizeUrl(" HTTP://example.com "));
        assertEquals("", ReadTextPolicy.normalizeUrl(null));
    }

    @Test
    public void readTextSummaryTruncates() {
        String longText = new String(new char[150]).replace('\0', 'a');
        assertTrue(ReadTextPolicy.isLong(longText));
        assertEquals(ReadTextPolicy.SUMMARY_MAX + 1, ReadTextPolicy.summary(longText).length());
        assertFalse(ReadTextPolicy.isLong("short"));
        assertEquals("a b", ReadTextPolicy.summary("a\nb"));
        assertEquals("", ReadTextPolicy.summary(null));
    }

    @Test
    public void integerRangeIsStableAndExplicitBoundsWin() {
        assertArrayEquals(new int[]{0, 1000}, IntegerFieldPolicy.range(null, null, 5));
        assertArrayEquals(new int[]{0, 2000}, IntegerFieldPolicy.range(null, null, 1500));
        assertArrayEquals(new int[]{-5, 20}, IntegerFieldPolicy.range(-5, 20, 3));
        assertArrayEquals(new int[]{0, 0}, IntegerFieldPolicy.range(0, 0, 0));
        assertEquals(10, IntegerFieldPolicy.clamp(50, 0, 10));
        assertEquals(0, IntegerFieldPolicy.clamp(-1, 0, 10));
        assertEquals(7, IntegerFieldPolicy.clamp(7, 0, 10));
    }

    @Test
    public void integerSummaryAndReset() {
        assertTrue(IntegerFieldPolicy.isModified(5, 3));
        assertFalse(IntegerFieldPolicy.isModified(3, 3));
        assertFalse(IntegerFieldPolicy.isModified(3, null));
        assertEquals("默认 3 · 已修改", IntegerFieldPolicy.summary(3, true, null));
        assertEquals("备注", IntegerFieldPolicy.summary(null, false, "备注"));
        assertEquals("备注 · 默认 3", IntegerFieldPolicy.summary(3, false, "备注"));
        assertNull(IntegerFieldPolicy.summary(null, false, null));
        assertEquals("恢复默认值（3）", IntegerFieldPolicy.resetText(3));
        assertNull(IntegerFieldPolicy.resetText(null));
    }

    @Test
    public void timeListDetectionAndSummary() {
        assertTrue(TimeFieldPolicy.isTimeList("execAtTimeList", "x", null, Collections.emptyList()));
        assertTrue(TimeFieldPolicy.isTimeList("customTimeList", "执行时间", null,
                Arrays.asList("08:00", "2000")));
        assertFalse(TimeFieldPolicy.isTimeList("customTimeList", "执行时间", null,
                Arrays.asList("abc", "1234567")));
        assertFalse(TimeFieldPolicy.isTimeList("otherList", "白名单", null, Collections.emptyList()));
        assertTrue(TimeFieldPolicy.looksLikeTime("8"));
        assertTrue(TimeFieldPolicy.looksLikeTime("0830"));
        assertTrue(TimeFieldPolicy.looksLikeTime("08:30:59"));
        assertFalse(TimeFieldPolicy.looksLikeTime("25:99"));
        assertEquals("0800", TimeFieldPolicy.formatTime("8:00"));
        assertEquals("083000", TimeFieldPolicy.formatTime("083000"));
        assertEquals("未设置", TimeFieldPolicy.listSummary(Collections.emptyList()));
        assertEquals("0800, 2000", TimeFieldPolicy.listSummary(Arrays.asList("8:00", "2000")));
        assertSame(Collections.emptyList(), TimeFieldPolicy.replaceAt(Collections.emptyList(), 0, "0800"));
        assertEquals(Arrays.asList("0900", "2000"),
                TimeFieldPolicy.replaceAt(Arrays.asList("0800", "2000"), 0, "0900"));
    }

    @Test
    public void searchResultPolicy() {
        assertEquals("字段A", SearchResultPolicy.title("字段A", "a"));
        assertEquals("a", SearchResultPolicy.title("  ", "a"));
        assertEquals("森林 · 蚂蚁森林", SearchResultPolicy.summary("森林", "蚂蚁森林"));
        assertEquals("森林", SearchResultPolicy.summary("森林", ""));
        assertTrue(SearchResultPolicy.shouldInclude(false, true));
        assertFalse(SearchResultPolicy.shouldInclude(true, true));
        assertTrue(SearchResultPolicy.shouldInclude(true, false));
    }
}
