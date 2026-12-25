package io.github.daqinshihuang.sesame.model.task.antSports;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SportsHomeCacheTest {

    @Test
    public void firstLoadThenHitWithinTtl() {
        AtomicInteger loads = new AtomicInteger();
        SportsHomeCache cache = new SportsHomeCache(30_000L);
        assertEquals("base", cache.get(SportsHomeCache.KEY_BASE_INFO, () -> {
            loads.incrementAndGet();
            return "base";
        }, 1_000L));
        assertEquals("base", cache.get(SportsHomeCache.KEY_BASE_INFO, () -> {
            loads.incrementAndGet();
            return "other";
        }, 2_000L));
        assertEquals(1, loads.get());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    public void ttlExpiryTriggersReload() {
        AtomicInteger loads = new AtomicInteger();
        SportsHomeCache cache = new SportsHomeCache(30_000L);
        cache.get("k", () -> "a" + loads.incrementAndGet(), 0L);
        cache.get("k", () -> "b" + loads.incrementAndGet(), 29_999L);
        cache.get("k", () -> "c" + loads.incrementAndGet(), 30_000L);
        assertEquals(2, loads.get());
    }

    @Test
    public void emptyOrNullResponseIsNotCached() {
        AtomicInteger loads = new AtomicInteger();
        SportsHomeCache cache = new SportsHomeCache();
        assertNull(cache.get("k", () -> {
            loads.incrementAndGet();
            return "  ";
        }, 0L));
        assertNull(cache.get("k", () -> {
            loads.incrementAndGet();
            return null;
        }, 1L));
        assertNull(cache.get("k", () -> {
            loads.incrementAndGet();
            return null;
        }, 2L));
        assertEquals(3, loads.get());
        assertEquals(3, cache.failures());
        assertEquals(0, cache.size());
    }

    @Test
    public void loaderExceptionIsSwallowedAndNotCached() {
        SportsHomeCache cache = new SportsHomeCache();
        assertNull(cache.get("k", () -> {
            throw new IllegalStateException("boom");
        }, 0L));
        assertEquals(1, cache.failures());
        assertEquals("ok", cache.get("k", () -> "ok", 1L));
    }

    @Test
    public void putAndPeekDoNotTriggerLoader() {
        SportsHomeCache cache = new SportsHomeCache();
        cache.put("k", "v", 100L);
        assertEquals("v", cache.peek("k"));
        assertEquals("v", cache.get("k", () -> {
            throw new AssertionError("should not load");
        }, 200L));
        assertNull(cache.peek("missing"));
    }

    @Test
    public void invalidateSingleKey() {
        SportsHomeCache cache = new SportsHomeCache();
        cache.put("a", "1", 0L);
        cache.put("b", "2", 0L);
        cache.invalidate("a");
        assertNull(cache.peek("a"));
        assertEquals("2", cache.peek("b"));
        assertEquals(1, cache.invalidations());
    }

    @Test
    public void invalidatePrefixClearsMatchingKeys() {
        SportsHomeCache cache = new SportsHomeCache();
        cache.put(SportsHomeCache.PREFIX_WORLD_MAP + "t1", "w1", 0L);
        cache.put(SportsHomeCache.PREFIX_WORLD_MAP + "t2", "w2", 0L);
        cache.put(SportsHomeCache.PREFIX_CITY_PATH + "c1", "p1", 0L);
        cache.put(SportsHomeCache.KEY_THEME_LIST, "themes", 0L);
        cache.invalidatePrefix(SportsHomeCache.PREFIX_WORLD_MAP);
        assertNull(cache.peek(SportsHomeCache.PREFIX_WORLD_MAP + "t1"));
        assertNull(cache.peek(SportsHomeCache.PREFIX_WORLD_MAP + "t2"));
        assertEquals("p1", cache.peek(SportsHomeCache.PREFIX_CITY_PATH + "c1"));
        assertEquals("themes", cache.peek(SportsHomeCache.KEY_THEME_LIST));
    }

    @Test
    public void invalidateAllClearsEverythingForNextRound() {
        SportsHomeCache cache = new SportsHomeCache();
        cache.put("a", "1", 0L);
        cache.put("b", "2", 0L);
        cache.invalidateAll();
        assertEquals(0, cache.size());
        assertNull(cache.peek("a"));
    }

    @Test
    public void zeroTtlNeverHits() {
        SportsHomeCache cache = new SportsHomeCache(0L);
        cache.put("k", "v", 0L);
        assertFalse(cache.isValid("k", 0L));
        assertEquals("fresh", cache.get("k", () -> "fresh", 0L));
    }

    @Test
    public void keyIsTrimmed() {
        SportsHomeCache cache = new SportsHomeCache();
        cache.put("  key ", "v", 0L);
        assertEquals("v", cache.peek("key"));
        assertTrue(cache.isValid(" key ", 1L));
    }

    @Test
    public void statsCanBeReset() {
        SportsHomeCache cache = new SportsHomeCache();
        cache.get("k", () -> "v", 0L);
        cache.get("k", () -> "v", 1L);
        assertEquals(1, cache.hits());
        cache.resetStats();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0, cache.failures());
        assertEquals(0, cache.invalidations());
    }

    @Test
    public void repeatedUserAccountLoadsCollapseToOne() {
        AtomicInteger loads = new AtomicInteger();
        SportsHomeCache cache = new SportsHomeCache(30_000L);
        for (int i = 0; i < 8; i++) {
            long now = 1_000L + i * 100L;
            String raw = cache.get(SportsHomeCache.KEY_USER_ACCOUNT,
                    () -> "{\"balance\":100" + loads.incrementAndGet() + "}", now);
            assertTrue(raw.contains("balance"));
        }
        assertEquals(1, loads.get());
    }
}
