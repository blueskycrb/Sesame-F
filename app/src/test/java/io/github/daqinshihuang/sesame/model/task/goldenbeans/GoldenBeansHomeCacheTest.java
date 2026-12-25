package io.github.daqinshihuang.sesame.model.task.goldenbeans;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class GoldenBeansHomeCacheTest {

    @Test
    public void firstGetLoadsAndSecondHitsCache() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        AtomicInteger loads = new AtomicInteger();
        GoldenBeansHomeCache.Loader loader = () -> {
            loads.incrementAndGet();
            return "{\"ok\":true}";
        };
        String a = cache.get(GoldenBeansHomeCache.KEY_HOME_FARM, loader, 1_000L);
        String b = cache.get(GoldenBeansHomeCache.KEY_HOME_FARM, loader, 2_000L);
        assertEquals("{\"ok\":true}", a);
        assertEquals(a, b);
        assertEquals(1, loads.get());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    public void expiredEntryReloads() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(5_000L);
        AtomicInteger loads = new AtomicInteger();
        GoldenBeansHomeCache.Loader loader = () -> "v" + loads.incrementAndGet();
        assertEquals("v1", cache.get(GoldenBeansHomeCache.KEY_GAME_LIST, loader, 0L));
        assertEquals("v1", cache.get(GoldenBeansHomeCache.KEY_GAME_LIST, loader, 4_999L));
        assertEquals("v2", cache.get(GoldenBeansHomeCache.KEY_GAME_LIST, loader, 5_000L));
        assertEquals(2, loads.get());
    }

    @Test
    public void emptyResponseIsNotCached() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        AtomicInteger loads = new AtomicInteger();
        GoldenBeansHomeCache.Loader loader = () -> {
            int n = loads.incrementAndGet();
            return n == 1 ? null : n == 2 ? "   " : "ok";
        };
        assertNull(cache.get(GoldenBeansHomeCache.KEY_MALL_ITEMS, loader, 0L));
        assertNull(cache.get(GoldenBeansHomeCache.KEY_MALL_ITEMS, loader, 1L));
        assertEquals("ok", cache.get(GoldenBeansHomeCache.KEY_MALL_ITEMS, loader, 2L));
        assertEquals(3, loads.get());
        assertEquals(2, cache.failures());
        assertEquals(0, cache.hits());
        assertEquals("ok", cache.get(GoldenBeansHomeCache.KEY_MALL_ITEMS, loader, 3L));
        assertEquals(1, cache.hits());
    }

    @Test
    public void loaderExceptionIsNotCached() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        AtomicInteger loads = new AtomicInteger();
        GoldenBeansHomeCache.Loader loader = () -> {
            if (loads.incrementAndGet() == 1) {
                throw new IllegalStateException("boom");
            }
            return "ok";
        };
        assertNull(cache.get(GoldenBeansHomeCache.KEY_MINER_HOME, loader, 0L));
        assertEquals("ok", cache.get(GoldenBeansHomeCache.KEY_MINER_HOME, loader, 1L));
        assertEquals(1, cache.failures());
    }

    @Test
    public void putAndPeekWithoutLoading() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        cache.put(GoldenBeansHomeCache.KEY_JAR_COUNT, "12", 100L);
        assertEquals("12", cache.peek(GoldenBeansHomeCache.KEY_JAR_COUNT));
        assertNull(cache.peek(GoldenBeansHomeCache.KEY_HOME_ALCHEMY));
        cache.put(GoldenBeansHomeCache.KEY_JAR_COUNT, "  ", 200L);
        assertEquals("12", cache.peek(GoldenBeansHomeCache.KEY_JAR_COUNT));
    }

    @Test
    public void invalidateSingleKeyKeepsOthers() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        cache.put(GoldenBeansHomeCache.KEY_HOME_FARM, "farm", 0L);
        cache.put(GoldenBeansHomeCache.KEY_TASK_LIST_FARM, "tasks", 0L);
        cache.invalidate(GoldenBeansHomeCache.KEY_HOME_FARM);
        assertNull(cache.peek(GoldenBeansHomeCache.KEY_HOME_FARM));
        assertEquals("tasks", cache.peek(GoldenBeansHomeCache.KEY_TASK_LIST_FARM));
        assertEquals(1, cache.invalidations());
    }

    @Test
    public void invalidateAllClearsEverything() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        cache.put(GoldenBeansHomeCache.KEY_HOME_FARM, "farm", 0L);
        cache.put(GoldenBeansHomeCache.KEY_MALL_ITEMS, "mall", 0L);
        cache.invalidateAll();
        assertNull(cache.peek(GoldenBeansHomeCache.KEY_HOME_FARM));
        assertNull(cache.peek(GoldenBeansHomeCache.KEY_MALL_ITEMS));
        assertFalse(cache.isValid(GoldenBeansHomeCache.KEY_HOME_FARM, 0L));
    }

    @Test
    public void distinctKeysAreCachedIndependently() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        AtomicInteger loads = new AtomicInteger();
        GoldenBeansHomeCache.Loader farm = () -> "farm" + loads.incrementAndGet();
        GoldenBeansHomeCache.Loader alchemy = () -> "alchemy" + loads.incrementAndGet();
        assertEquals("farm1", cache.get(GoldenBeansHomeCache.KEY_HOME_FARM, farm, 0L));
        assertEquals("alchemy2", cache.get(GoldenBeansHomeCache.KEY_HOME_ALCHEMY, alchemy, 0L));
        assertEquals("farm1", cache.get(GoldenBeansHomeCache.KEY_HOME_FARM, farm, 1L));
        assertEquals(2, loads.get());
    }

    @Test
    public void isValidHonoursTtl() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(1_000L);
        cache.put(GoldenBeansHomeCache.KEY_GAME_LIST, "g", 100L);
        assertTrue(cache.isValid(GoldenBeansHomeCache.KEY_GAME_LIST, 1_099L));
        assertFalse(cache.isValid(GoldenBeansHomeCache.KEY_GAME_LIST, 1_100L));
    }

    @Test
    public void zeroTtlDisablesCaching() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(0L);
        AtomicInteger loads = new AtomicInteger();
        GoldenBeansHomeCache.Loader loader = () -> "v" + loads.incrementAndGet();
        assertEquals("v1", cache.get(GoldenBeansHomeCache.KEY_GAME_LIST, loader, 0L));
        assertEquals("v2", cache.get(GoldenBeansHomeCache.KEY_GAME_LIST, loader, 1L));
        assertEquals(0, cache.hits());
    }

    @Test
    public void resetStatsClearsCounters() {
        GoldenBeansHomeCache cache = new GoldenBeansHomeCache(30_000L);
        cache.get(GoldenBeansHomeCache.KEY_GAME_LIST, () -> "x", 0L);
        cache.get(GoldenBeansHomeCache.KEY_GAME_LIST, () -> "x", 1L);
        cache.resetStats();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0, cache.failures());
        assertEquals(0, cache.invalidations());
    }
}
