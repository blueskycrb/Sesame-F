package io.github.daqinshihuang.sesame.model.task.antOcean;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class OceanHomeCacheTest {

    @Test
    public void hitWithinTtlDoesNotReload() {
        OceanHomeCache cache = new OceanHomeCache();
        AtomicInteger calls = new AtomicInteger();
        OceanHomeCache.Loader loader = () -> "raw-" + calls.incrementAndGet();

        assertEquals("raw-1", cache.get(OceanHomeCache.KEY_HOME_PAGE, loader, 1_000L));
        assertEquals("raw-1", cache.get(OceanHomeCache.KEY_HOME_PAGE, loader, 2_000L));
        assertEquals(1, calls.get());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    public void keysAreIndependentAndOneInvalidationKeepsOthers() {
        OceanHomeCache cache = new OceanHomeCache();
        AtomicInteger home = new AtomicInteger();
        AtomicInteger sea = new AtomicInteger();

        assertEquals("h1", cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "h" + home.incrementAndGet(), 1_000L));
        assertEquals("s1", cache.get(OceanHomeCache.KEY_SEA_AREA, () -> "s" + sea.incrementAndGet(), 1_000L));
        // 两个槽位各自命中
        assertEquals("h1", cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "h" + home.incrementAndGet(), 1_100L));
        assertEquals("s1", cache.get(OceanHomeCache.KEY_SEA_AREA, () -> "s" + sea.incrementAndGet(), 1_100L));
        assertEquals(1, home.get());
        assertEquals(1, sea.get());

        cache.invalidate(OceanHomeCache.KEY_HOME_PAGE);
        assertEquals("h2", cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "h" + home.incrementAndGet(), 1_200L));
        assertEquals("s1", cache.get(OceanHomeCache.KEY_SEA_AREA, () -> "s" + sea.incrementAndGet(), 1_200L));
        assertEquals(2, home.get());
        assertEquals(1, sea.get());
        assertEquals(1, cache.invalidations());
    }

    @Test
    public void reloadsAfterTtlExpires() {
        OceanHomeCache cache = new OceanHomeCache(5_000L);
        AtomicInteger calls = new AtomicInteger();
        OceanHomeCache.Loader loader = () -> "raw-" + calls.incrementAndGet();

        assertEquals("raw-1", cache.get(OceanHomeCache.KEY_ANTFISH_HOME, loader, 1_000L));
        assertEquals("raw-1", cache.get(OceanHomeCache.KEY_ANTFISH_HOME, loader, 5_999L));
        assertEquals(1, calls.get());
        assertEquals("raw-2", cache.get(OceanHomeCache.KEY_ANTFISH_HOME, loader, 6_000L));
        assertEquals(2, calls.get());
        assertEquals(1, cache.hits());
        assertEquals(2, cache.misses());
    }

    @Test
    public void invalidateAllClearsEverySlot() {
        OceanHomeCache cache = new OceanHomeCache();
        cache.put(OceanHomeCache.KEY_HOME_PAGE, "h", 1_000L);
        cache.put(OceanHomeCache.KEY_SEA_AREA, "s", 1_000L);
        assertTrue(cache.isValid(OceanHomeCache.KEY_HOME_PAGE, 1_001L));
        cache.invalidateAll();
        assertFalse(cache.isValid(OceanHomeCache.KEY_HOME_PAGE, 1_001L));
        assertFalse(cache.isValid(OceanHomeCache.KEY_SEA_AREA, 1_001L));
        assertEquals(1, cache.invalidations());
    }

    @Test
    public void emptyOrBlankResultIsNotCached() {
        OceanHomeCache cache = new OceanHomeCache();
        assertNull(cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "", 1_000L));
        assertNull(cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "   ", 1_001L));
        assertEquals(2, cache.failures());
        assertNull(cache.peek(OceanHomeCache.KEY_HOME_PAGE));
        assertEquals("raw", cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "raw", 1_002L));
        assertEquals(2, cache.failures());
        assertEquals("raw", cache.peek(OceanHomeCache.KEY_HOME_PAGE));
    }

    @Test
    public void nullLoaderTreatedAsFailure() {
        OceanHomeCache cache = new OceanHomeCache();
        assertNull(cache.get(OceanHomeCache.KEY_HOME_PAGE, null, 1_000L));
        assertEquals(1, cache.failures());
        assertEquals(1, cache.misses());
        assertFalse(cache.isValid(OceanHomeCache.KEY_HOME_PAGE, 1_001L));
    }

    @Test
    public void loaderExceptionTreatedAsFailure() {
        OceanHomeCache cache = new OceanHomeCache();
        assertNull(cache.get(OceanHomeCache.KEY_SEA_AREA, () -> {
            throw new IllegalStateException("boom");
        }, 1_000L));
        assertEquals(1, cache.failures());
        assertEquals(1, cache.misses());
        assertFalse(cache.isValid(OceanHomeCache.KEY_SEA_AREA, 1_001L));
    }

    @Test
    public void putMakesSnapshotValidWithoutLoading() {
        OceanHomeCache cache = new OceanHomeCache(10_000L);
        AtomicInteger calls = new AtomicInteger();
        cache.put(OceanHomeCache.KEY_HOME_PAGE, "prefetched", 5_000L);
        assertTrue(cache.isValid(OceanHomeCache.KEY_HOME_PAGE, 5_000L));
        assertFalse(cache.isValid(OceanHomeCache.KEY_HOME_PAGE, 15_000L));
        assertEquals("prefetched", cache.get(OceanHomeCache.KEY_HOME_PAGE,
                () -> "would-" + calls.incrementAndGet(), 6_000L));
        assertEquals(0, calls.get());
        assertNull(cache.peek(OceanHomeCache.KEY_SEA_AREA));
    }

    @Test
    public void zeroTtlDisablesCache() {
        OceanHomeCache cache = new OceanHomeCache(0L);
        AtomicInteger calls = new AtomicInteger();
        OceanHomeCache.Loader loader = () -> "r" + calls.incrementAndGet();
        assertEquals("r1", cache.get(OceanHomeCache.KEY_HOME_PAGE, loader, 1_000L));
        assertEquals("r2", cache.get(OceanHomeCache.KEY_HOME_PAGE, loader, 1_001L));
        assertEquals(0, cache.hits());
        assertEquals(2, cache.misses());
        assertFalse(cache.isValid(OceanHomeCache.KEY_HOME_PAGE, 1_001L));
    }

    @Test
    public void resetStatsClearsCountersOnly() {
        OceanHomeCache cache = new OceanHomeCache();
        cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "a", 1_000L);
        cache.get(OceanHomeCache.KEY_HOME_PAGE, () -> "a", 1_100L);
        cache.get(OceanHomeCache.KEY_SEA_AREA, () -> "", 1_200L);
        cache.invalidate(OceanHomeCache.KEY_HOME_PAGE);
        cache.resetStats();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0, cache.failures());
        assertEquals(0, cache.invalidations());
    }
}
