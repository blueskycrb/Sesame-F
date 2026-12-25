package io.github.daqinshihuang.sesame.model.task.antStall;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class StallHomeCacheTest {

    @Test
    public void secondGetInsideTtlHitsCacheWithoutReloading() throws Exception {
        StallHomeCache cache = new StallHomeCache(30_000L);
        AtomicInteger loads = new AtomicInteger();
        StallHomeCache.Loader loader = () -> {
            loads.incrementAndGet();
            return "{\"ok\":1}";
        };
        String first = cache.get(StallHomeCache.KEY_SELF_HOME, loader, 1_000L);
        String second = cache.get(StallHomeCache.KEY_SELF_HOME, loader, 5_000L);
        assertEquals(first, second);
        assertEquals(1, loads.get());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    public void entryExpiresAfterTtl() throws Exception {
        StallHomeCache cache = new StallHomeCache(1_000L);
        AtomicInteger loads = new AtomicInteger();
        StallHomeCache.Loader loader = () -> "v" + loads.incrementAndGet();
        assertEquals("v1", cache.get("k", loader, 0L));
        assertEquals("v2", cache.get("k", loader, 1_000L));
        assertEquals(2, loads.get());
        assertEquals(0, cache.hits());
    }

    @Test
    public void zeroTtlDisablesCaching() throws Exception {
        StallHomeCache cache = new StallHomeCache(0L);
        AtomicInteger loads = new AtomicInteger();
        StallHomeCache.Loader loader = () -> "v" + loads.incrementAndGet();
        cache.get("k", loader, 0L);
        cache.get("k", loader, 0L);
        assertEquals(2, loads.get());
        assertFalse(cache.isValid("k", 0L));
    }

    @Test
    public void emptyOrBlankResponseIsNotCached() throws Exception {
        StallHomeCache cache = new StallHomeCache(30_000L);
        AtomicInteger loads = new AtomicInteger();
        StallHomeCache.Loader loader = () -> loads.incrementAndGet() == 1 ? " " : "{\"ok\":1}";
        assertNull(cache.get("k", loader, 0L));
        assertEquals(1, cache.failures());
        assertFalse(cache.isValid("k", 0L));
        assertEquals("{\"ok\":1}", cache.get("k", loader, 0L));
        assertEquals(2, loads.get());
    }

    @Test
    public void throwingLoaderReturnsNullAndDoesNotCache() throws Exception {
        StallHomeCache cache = new StallHomeCache(30_000L);
        assertNull(cache.get("k", () -> {
            throw new RuntimeException("boom");
        }, 0L));
        assertFalse(cache.isValid("k", 0L));
        assertEquals(1, cache.failures());
    }

    @Test
    public void invalidateSingleKeyKeepsOtherKeys() throws Exception {
        StallHomeCache cache = new StallHomeCache(30_000L);
        AtomicInteger loads = new AtomicInteger();
        StallHomeCache.Loader loader = () -> "v" + loads.incrementAndGet();
        cache.get(StallHomeCache.KEY_SELF_HOME, loader, 0L);
        cache.get(StallHomeCache.KEY_SHOP_LIST, loader, 0L);
        cache.invalidate(StallHomeCache.KEY_SHOP_LIST);
        assertTrue(cache.isValid(StallHomeCache.KEY_SELF_HOME, 100L));
        assertFalse(cache.isValid(StallHomeCache.KEY_SHOP_LIST, 100L));
        cache.get(StallHomeCache.KEY_SHOP_LIST, loader, 100L);
        assertEquals(3, loads.get());
    }

    @Test
    public void invalidateAllClearsEverySlot() throws Exception {
        StallHomeCache cache = new StallHomeCache(30_000L);
        cache.put(StallHomeCache.KEY_SELF_HOME, "a", 0L);
        cache.put(StallHomeCache.KEY_RANK_INVITE_OPEN, "b", 0L);
        cache.invalidateAll();
        assertNull(cache.peek(StallHomeCache.KEY_SELF_HOME));
        assertNull(cache.peek(StallHomeCache.KEY_RANK_INVITE_OPEN));
        assertEquals(1, cache.invalidations());
    }

    @Test
    public void putAndPeekWithoutLoader() throws Exception {
        StallHomeCache cache = new StallHomeCache(30_000L);
        cache.put(" k ", "raw", 10L);
        assertEquals("raw", cache.peek("k"));
        assertTrue(cache.isValid("k", 20L));
        cache.put("k", "  ", 30L);
        assertEquals("raw", cache.peek("k"));
    }

    @Test
    public void statsReset() throws Exception {
        StallHomeCache cache = new StallHomeCache(30_000L);
        cache.get("a", () -> "v", 0L);
        cache.get("a", () -> "v", 1L);
        cache.invalidate("a");
        cache.resetStats();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0, cache.invalidations());
        assertEquals(30_000L, cache.ttlMs());
    }
}
