package io.github.daqinshihuang.sesame.model.normal.answerAI;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class AnswerAICacheTest {

    private static final List<String> OPTIONS = Arrays.asList("北京", "上海", "广州");

    @Test
    public void normalizeFullWidthAndPunctuation() throws Exception {
        assertEquals("abc123", AnswerAICache.normalize("ＡＢＣ １２３！？"));
        assertEquals("北京上海", AnswerAICache.normalize(" 北 京，上海。"));
        assertEquals("", AnswerAICache.normalize(null));
        assertEquals("", AnswerAICache.normalize(" ！？。， "));
    }

    @Test
    public void keyIgnoresWhitespaceCaseAndPunctuation() throws Exception {
        String a = AnswerAICache.key("1 + 1 = ?", OPTIONS);
        String b = AnswerAICache.key("１＋１＝？", Arrays.asList(" 北京 ", "上海。", "广州"));
        assertEquals(a, b);
    }

    @Test
    public void keyDependsOnOptionOrder() throws Exception {
        String a = AnswerAICache.key("首都", Arrays.asList("北京", "上海"));
        String b = AnswerAICache.key("首都", Arrays.asList("上海", "北京"));
        assertFalse(a.equals(b));
    }

    @Test
    public void missThenPutThenHit() throws Exception {
        AnswerAICache cache = new AnswerAICache();
        assertNull(cache.get("首都", OPTIONS, 1_000L));
        assertTrue(cache.put("首都", OPTIONS, "北京", 1_000L));
        assertEquals("北京", cache.get("首都", OPTIONS, 2_000L));
        assertEquals(1L, cache.hits());
        assertEquals(1L, cache.misses());
        assertEquals(1L, cache.puts());
    }

    @Test
    public void putRejectsEmptyOrForeignAnswer() throws Exception {
        AnswerAICache cache = new AnswerAICache();
        assertFalse(cache.put("首都", OPTIONS, "", 1_000L));
        assertFalse(cache.put("首都", OPTIONS, "   ", 1_000L));
        assertFalse(cache.put("首都", OPTIONS, null, 1_000L));
        assertFalse(cache.put("首都", OPTIONS, "深圳", 1_000L));
        assertEquals(0, cache.size());
        assertEquals(0L, cache.puts());
    }

    @Test
    public void putRejectsNullOrEmptyOptions() throws Exception {
        AnswerAICache cache = new AnswerAICache();
        assertFalse(cache.put("首都", null, "北京", 1_000L));
        assertFalse(cache.put("首都", Collections.<String>emptyList(), "北京", 1_000L));
        assertNull(cache.get("首都", Collections.<String>emptyList(), 1_000L));
    }

    @Test
    public void ttlExpires() throws Exception {
        AnswerAICache cache = new AnswerAICache(10_000L, 16);
        assertTrue(cache.put("首都", OPTIONS, "北京", 1_000L));
        assertEquals("北京", cache.get("首都", OPTIONS, 10_999L));
        assertNull(cache.get("首都", OPTIONS, 11_000L));
        assertEquals(0, cache.size());
    }

    @Test
    public void lruEvictsLeastRecentlyUsed() throws Exception {
        AnswerAICache cache = new AnswerAICache(60_000L, 2);
        List<String> o = Collections.singletonList("A");
        assertTrue(cache.put("q1", o, "A", 1_000L));
        assertTrue(cache.put("q2", o, "A", 1_000L));
        // 访问 q1，使其成为最近使用；q2 变成最旧
        assertNotNull(cache.get("q1", o, 1_000L));
        assertTrue(cache.put("q3", o, "A", 1_000L));
        assertEquals(2, cache.size());
        assertNotNull(cache.get("q1", o, 1_000L));
        assertNull(cache.get("q2", o, 1_000L));
        assertNotNull(cache.get("q3", o, 1_000L));
        assertEquals(1L, cache.evictions());
    }

    @Test
    public void overwriteRefreshesAnswerAndTtl() throws Exception {
        AnswerAICache cache = new AnswerAICache(10_000L, 8);
        assertTrue(cache.put("首都", OPTIONS, "北京", 1_000L));
        assertTrue(cache.put("首都", OPTIONS, "上海", 8_000L));
        assertEquals("上海", cache.get("首都", OPTIONS, 17_000L));
        assertNull(cache.get("首都", OPTIONS, 18_000L));
        assertEquals(0, cache.size());
    }

    @Test
    public void invalidateRemovesEntry() throws Exception {
        AnswerAICache cache = new AnswerAICache();
        assertTrue(cache.put("首都", OPTIONS, "北京", 1_000L));
        cache.invalidate("首都", OPTIONS);
        assertEquals(0, cache.size());
        assertNull(cache.get("首都", OPTIONS, 1_000L));
    }

    @Test
    public void clearEmptiesEntries() throws Exception {
        AnswerAICache cache = new AnswerAICache();
        assertTrue(cache.put("首都", OPTIONS, "北京", 1_000L));
        assertTrue(cache.put("城市", OPTIONS, "上海", 1_000L));
        cache.clear();
        assertEquals(0, cache.size());
        assertNull(cache.get("首都", OPTIONS, 1_000L));
    }

    @Test
    public void differentQuestionOrOptionsMiss() throws Exception {
        AnswerAICache cache = new AnswerAICache();
        assertTrue(cache.put("首都", OPTIONS, "北京", 1_000L));
        assertNull(cache.get("省会", OPTIONS, 1_000L));
        // 选项列表不同视为不同题（key 含选项），不复用旧答案
        assertNull(cache.get("首都", Arrays.asList("北京", "上海"), 1_000L));
        assertNull(cache.get("首都", Arrays.asList("广州", "北京"), 1_000L));
    }

    @Test
    public void shortKeyIsStableHash() throws Exception {
        String k1 = AnswerAICache.shortKey("首都", OPTIONS);
        String k2 = AnswerAICache.shortKey(" 首都 ", OPTIONS);
        assertEquals(k1, k2);
        assertEquals(8, k1.length());
    }
}
