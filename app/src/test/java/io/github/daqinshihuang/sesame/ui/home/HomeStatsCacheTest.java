package io.github.daqinshihuang.sesame.ui.home;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class HomeStatsCacheTest {

    @Before
    public void setUp() {
        HomeStatsCache.clear();
        HomeStatsCache.setCapacity(HomeStatsCache.DEFAULT_CAPACITY);
    }

    @After
    public void tearDown() {
        HomeStatsCache.clear();
        HomeStatsCache.setCapacity(HomeStatsCache.DEFAULT_CAPACITY);
    }

    @Test
    public void missOnEmptyCountsMiss() {
        assertNull(HomeStatsCache.<String>get("u1", 1L, 10L, "2026-12-23"));
        assertEquals(1L, HomeStatsCache.misses());
        assertEquals(0L, HomeStatsCache.hits());
        assertEquals(0, HomeStatsCache.size());
    }

    @Test
    public void putThenGetSameStampHits() {
        HomeStatsCache.put("u1", 100L, 20L, "2026-12-23", "v1");
        assertEquals("v1", HomeStatsCache.<String>get("u1", 100L, 20L, "2026-12-23"));
        assertEquals(1L, HomeStatsCache.hits());
        assertEquals(0L, HomeStatsCache.misses());
        assertEquals(1, HomeStatsCache.size());
    }

    @Test
    public void modifiedChangeMissesOldStamp() {
        HomeStatsCache.put("u1", 100L, 20L, "d", "v1");
        assertNull(HomeStatsCache.<String>get("u1", 101L, 20L, "d"));
        assertEquals(1L, HomeStatsCache.misses());
        // 旧时间戳查询不驱逐条目，新写入会用新戳覆盖
        assertEquals("v1", HomeStatsCache.<String>get("u1", 100L, 20L, "d"));
    }

    @Test
    public void lengthChangeMissesOldStamp() {
        HomeStatsCache.put("u1", 100L, 20L, "d", "v1");
        assertNull(HomeStatsCache.<String>get("u1", 100L, 21L, "d"));
        assertEquals(1L, HomeStatsCache.misses());
    }

    @Test
    public void dayKeyChangeInvalidatesEntry() {
        HomeStatsCache.put("u1", 100L, 20L, "2026-12-22", "v1");
        assertNull(HomeStatsCache.<String>get("u1", 100L, 20L, "2026-12-23"));
        assertNull(HomeStatsCache.<String>get("u1", 100L, 20L, null));
        assertEquals(2L, HomeStatsCache.misses());
    }

    @Test
    public void nullDayKeyNormToEmpty() {
        HomeStatsCache.put("u1", 1L, 2L, null, "v1");
        assertEquals("v1", HomeStatsCache.<String>get("u1", 1L, 2L, ""));
    }

    @Test
    public void invalidateRemovesEntryWithoutCounting() {
        HomeStatsCache.put("u1", 1L, 2L, "d", "v1");
        HomeStatsCache.invalidate("u1");
        assertEquals(0, HomeStatsCache.size());
        assertNull(HomeStatsCache.<String>get("u1", 1L, 2L, "d"));
        assertEquals(1L, HomeStatsCache.misses());
    }

    @Test
    public void lruEvictsLeastRecentlyUsed() {
        HomeStatsCache.setCapacity(2);
        HomeStatsCache.put("a", 1L, 1L, "d", "A");
        HomeStatsCache.put("b", 1L, 1L, "d", "B");
        // 访问 a，使 b 成为最久未使用
        assertEquals("A", HomeStatsCache.<String>get("a", 1L, 1L, "d"));
        HomeStatsCache.put("c", 1L, 1L, "d", "C");
        assertEquals(2, HomeStatsCache.size());
        assertNull(HomeStatsCache.<String>get("b", 1L, 1L, "d"));
        assertEquals("A", HomeStatsCache.<String>get("a", 1L, 1L, "d"));
        assertEquals("C", HomeStatsCache.<String>get("c", 1L, 1L, "d"));
    }

    @Test
    public void capacityOneKeepsNewest() {
        HomeStatsCache.setCapacity(1);
        HomeStatsCache.put("a", 1L, 1L, "d", "A");
        HomeStatsCache.put("b", 1L, 1L, "d", "B");
        assertEquals(1, HomeStatsCache.size());
        assertEquals("B", HomeStatsCache.<String>get("b", 1L, 1L, "d"));
        assertNull(HomeStatsCache.<String>get("a", 1L, 1L, "d"));
    }

    @Test
    public void setCapacityTrimsImmediatelyAndClampsToOne() {
        HomeStatsCache.setCapacity(5);
        for (int i = 0; i < 4; i++) {
            HomeStatsCache.put("k" + i, 1L, 1L, "d", i);
        }
        HomeStatsCache.setCapacity(2);
        assertEquals(2, HomeStatsCache.size());
        HomeStatsCache.setCapacity(0);
        assertEquals(1, HomeStatsCache.size());
    }

    @Test
    public void putNullValueIgnored() {
        HomeStatsCache.put("u1", 1L, 1L, "d", null);
        assertEquals(0, HomeStatsCache.size());
        assertNull(HomeStatsCache.<String>get("u1", 1L, 1L, "d"));
    }

    @Test
    public void nullKeyNormalizedToEmpty() {
        HomeStatsCache.put(null, 1L, 1L, "d", "v");
        assertEquals("v", HomeStatsCache.<String>get("", 1L, 1L, "d"));
        assertEquals("v", HomeStatsCache.<String>get(null, 1L, 1L, "d"));
    }

    @Test
    public void trimKeyLookupMatches() {
        HomeStatsCache.put(" u1 ", 1L, 1L, "d", "v");
        assertEquals("v", HomeStatsCache.<String>get("u1", 1L, 1L, "d"));
    }

    @Test
    public void putSameKeyReplacesStamp() {
        HomeStatsCache.put("u1", 1L, 1L, "d", "old");
        HomeStatsCache.put("u1", 2L, 2L, "d", "new");
        assertEquals(1, HomeStatsCache.size());
        assertNull(HomeStatsCache.<String>get("u1", 1L, 1L, "d"));
        assertEquals("new", HomeStatsCache.<String>get("u1", 2L, 2L, "d"));
    }

    @Test
    public void clearResetsEntriesAndCounters() {
        HomeStatsCache.put("u1", 1L, 1L, "d", "v");
        HomeStatsCache.<String>get("u1", 1L, 1L, "d");
        HomeStatsCache.<String>get("missing", 1L, 1L, "d");
        HomeStatsCache.clear();
        assertEquals(0, HomeStatsCache.size());
        assertEquals(0L, HomeStatsCache.hits());
        assertEquals(0L, HomeStatsCache.misses());
    }

    @Test
    public void cachedObjectReferenceIsSameInstance() {
        Object payload = new Object();
        HomeStatsCache.put("u1", 1L, 1L, "d", payload);
        assertSame(payload, HomeStatsCache.get("u1", 1L, 1L, "d"));
    }
}
