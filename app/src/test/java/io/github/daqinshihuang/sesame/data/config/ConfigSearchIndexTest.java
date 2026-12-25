package io.github.daqinshihuang.sesame.data.config;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ConfigSearchIndexTest {

    private static ConfigSearchIndex<String> sample() {
        ConfigSearchIndex<String> index = new ConfigSearchIndex<>();
        index.add("forest", "森林任务", "forestTask", "自动收取能量");
        index.add("member", "会员任务", "memberTask", "积分秒杀");
        index.add("black", "黑名单", "blackList", null);
        return index;
    }

    @Test
    public void matchesNameCodeAndDescription() {
        ConfigSearchIndex<String> index = sample();
        assertEquals(Arrays.asList("forest"), index.search("森林"));
        assertEquals(Arrays.asList("forest"), index.search("FOREST"));
        assertEquals(Arrays.asList("forest"), index.search("能量"));
        assertEquals(Arrays.asList("forest", "member"), index.search("任务"));
    }

    @Test
    public void queryIsTrimmedAndCaseInsensitive() {
        ConfigSearchIndex<String> index = sample();
        assertEquals(Arrays.asList("member"), index.search("  MEMBERTASK  "));
    }

    @Test
    public void emptyQueryReturnsNothing() {
        ConfigSearchIndex<String> index = sample();
        assertTrue(index.search("").isEmpty());
        assertTrue(index.search("   ").isEmpty());
        assertTrue(index.search(null).isEmpty());
    }

    @Test
    public void noMatchReturnsEmpty() {
        ConfigSearchIndex<String> index = sample();
        assertTrue(index.search("不存在的关键字").isEmpty());
    }

    @Test
    public void preservesInsertionOrderAndSize() {
        ConfigSearchIndex<String> index = sample();
        assertEquals(3, index.size());
        List<String> hits = index.search("t");
        assertEquals(Arrays.asList("forest", "member", "black"), hits);
    }

    @Test
    public void nullNameAndDescriptionAreSafe() {
        ConfigSearchIndex<String> index = new ConfigSearchIndex<>();
        index.add("x", null, "codeX", null);
        assertEquals(Arrays.asList("x"), index.search("codex"));
        assertTrue(index.search("null").isEmpty());
    }
}
