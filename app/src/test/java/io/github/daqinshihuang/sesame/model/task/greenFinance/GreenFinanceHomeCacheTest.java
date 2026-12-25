package io.github.daqinshihuang.sesame.model.task.greenFinance;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class GreenFinanceHomeCacheTest {

    @Test
    public void cachesNonNullResponseWithinTtl() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        AtomicInteger loads = new AtomicInteger();
        GreenFinanceHomeCache.Loader loader = () -> {
            loads.incrementAndGet();
            return "{\"ok\":true}";
        };
        assertEquals("{\"ok\":true}", cache.get(GreenFinanceHomeCache.KEY_INDEX, loader, 100L));
        assertEquals("{\"ok\":true}", cache.get(GreenFinanceHomeCache.KEY_INDEX, loader, 200L));
        assertEquals(1, loads.get());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
        assertEquals(1, cache.size());
        assertTrue(cache.isValid(GreenFinanceHomeCache.KEY_INDEX, 100L));
        assertTrue(cache.isValid(GreenFinanceHomeCache.KEY_INDEX, 1099L));
        assertFalse(cache.isValid(GreenFinanceHomeCache.KEY_INDEX, 1100L));
    }

    @Test
    public void reloadsAfterTtlExpires() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(500L);
        AtomicInteger loads = new AtomicInteger();
        GreenFinanceHomeCache.Loader loader = () -> "r" + loads.incrementAndGet();
        assertEquals("r1", cache.get(GreenFinanceHomeCache.KEY_EXPIRE, loader, 0L));
        assertEquals("r2", cache.get(GreenFinanceHomeCache.KEY_EXPIRE, loader, 500L));
        assertEquals(2, loads.get());
        assertEquals(2, cache.misses());
        assertEquals(0, cache.hits());
    }

    @Test
    public void nullEmptyAndThrowingLoadersAreNotCached() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        AtomicInteger loads = new AtomicInteger();
        assertNull(cache.get("k", () -> null, 10L));
        assertNull(cache.get("k", () -> "   ", 10L));
        assertNull(cache.get("k", () -> {
            loads.incrementAndGet();
            throw new RuntimeException("boom");
        }, 10L));
        assertFalse(cache.isValid("k", 10L));
        assertEquals(3, cache.failures());
        assertEquals(0, cache.size());
        assertEquals("ok", cache.get("k", () -> "ok", 20L));
        assertTrue(cache.isValid("k", 20L));
    }

    @Test
    public void zeroTtlNeverHits() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(0L);
        AtomicInteger loads = new AtomicInteger();
        GreenFinanceHomeCache.Loader loader = () -> "v" + loads.incrementAndGet();
        assertEquals("v1", cache.get("k", loader, 0L));
        assertEquals("v2", cache.get("k", loader, 0L));
        assertEquals(2, loads.get());
        assertFalse(cache.isValid("k", 0L));
    }

    @Test
    public void putStoresSnapshotAndPeekDoesNotLoad() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        cache.put(GreenFinanceHomeCache.PREFIX_TICK + "lsxd", "[{\"status\":\"N\"}]", 5L);
        cache.put(" ", "ignored", 5L);
        assertEquals("[{\"status\":\"N\"}]", cache.peek(GreenFinanceHomeCache.PREFIX_TICK + "lsxd"));
        assertNull(cache.peek("missing"));
        assertEquals(1, cache.size());
    }

    @Test
    public void invalidateRemovesSingleKey() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        cache.put(GreenFinanceHomeCache.KEY_INDEX, "idx", 0L);
        cache.put(GreenFinanceHomeCache.KEY_EXPIRE, "exp", 0L);
        cache.invalidate(GreenFinanceHomeCache.KEY_INDEX);
        assertNull(cache.peek(GreenFinanceHomeCache.KEY_INDEX));
        assertEquals("exp", cache.peek(GreenFinanceHomeCache.KEY_EXPIRE));
        assertEquals(1, cache.invalidations());
    }

    @Test
    public void invalidatePrefixClearsMatchingSlotsOnly() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        cache.put(GreenFinanceHomeCache.PREFIX_SIGN_IN + "PLAY1", "s1", 0L);
        cache.put(GreenFinanceHomeCache.PREFIX_SIGN_IN + "PLAY2", "s2", 0L);
        cache.put(GreenFinanceHomeCache.KEY_EXPIRE, "exp", 0L);
        cache.invalidatePrefix(GreenFinanceHomeCache.PREFIX_SIGN_IN);
        assertNull(cache.peek(GreenFinanceHomeCache.PREFIX_SIGN_IN + "PLAY1"));
        assertNull(cache.peek(GreenFinanceHomeCache.PREFIX_SIGN_IN + "PLAY2"));
        assertEquals("exp", cache.peek(GreenFinanceHomeCache.KEY_EXPIRE));
        assertEquals(1, cache.size());
    }

    @Test
    public void invalidateAllClearsEverything() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        cache.put(GreenFinanceHomeCache.PREFIX_RANKING + "0", "p0", 0L);
        cache.put(GreenFinanceHomeCache.PREFIX_FRIEND + "u1", "f1", 0L);
        cache.invalidateAll();
        assertEquals(0, cache.size());
        assertNull(cache.peek(GreenFinanceHomeCache.PREFIX_RANKING + "0"));
    }

    @Test
    public void prefixWithEmptyStringIsNoop() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        cache.put("a", "1", 0L);
        cache.invalidatePrefix("  ");
        assertEquals(1, cache.size());
    }

    @Test
    public void resetStatsKeepsEntries() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(1000L);
        cache.get("a", () -> "1", 0L);
        cache.get("a", () -> "2", 1L);
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
        cache.resetStats();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0, cache.failures());
        assertEquals(0, cache.invalidations());
        assertEquals(1, cache.size());
    }

    @Test
    public void ttlAccessorAndLoaderReturningSameInstance() {
        GreenFinanceHomeCache cache = new GreenFinanceHomeCache(250L);
        assertEquals(250L, cache.ttlMs());
        String raw = "{\"success\":true}";
        String first = cache.get(GreenFinanceHomeCache.PREFIX_TASK_QUERY + "AP1", () -> raw, 1L);
        String second = cache.get(GreenFinanceHomeCache.PREFIX_TASK_QUERY + "AP1", () -> "other", 2L);
        assertSame(raw, first);
        assertSame(first, second);
    }
}
