package io.github.daqinshihuang.sesame.model.task.antDodo;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class DodoHomeCacheTest {

    @Test
    public void hitWithinTtlDoesNotReload() {
        DodoHomeCache cache = new DodoHomeCache();
        AtomicInteger calls = new AtomicInteger();
        DodoHomeCache.Loader loader = () -> "raw-" + calls.incrementAndGet();

        assertEquals("raw-1", cache.get(loader, 1_000L));
        assertEquals("raw-1", cache.get(loader, 2_000L));
        assertEquals(1, calls.get());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());
    }

    @Test
    public void reloadsAfterTtlExpires() {
        DodoHomeCache cache = new DodoHomeCache(5_000L);
        AtomicInteger calls = new AtomicInteger();
        DodoHomeCache.Loader loader = () -> "raw-" + calls.incrementAndGet();

        assertEquals("raw-1", cache.get(loader, 1_000L));
        // 4999ms 时仍有效
        assertEquals("raw-1", cache.get(loader, 5_999L));
        assertEquals(1, calls.get());
        // 到 6000ms 正好过期
        assertEquals("raw-2", cache.get(loader, 6_000L));
        assertEquals(2, calls.get());
        assertEquals(1, cache.hits());
        assertEquals(2, cache.misses());
    }

    @Test
    public void invalidateForcesReload() {
        DodoHomeCache cache = new DodoHomeCache();
        AtomicInteger calls = new AtomicInteger();
        DodoHomeCache.Loader loader = () -> "raw-" + calls.incrementAndGet();

        assertEquals("raw-1", cache.get(loader, 1_000L));
        cache.invalidate();
        assertFalse(cache.isValid(1_100L));
        assertEquals("raw-2", cache.get(loader, 1_100L));
        assertEquals(2, calls.get());
        assertEquals(1, cache.invalidations());
    }

    @Test
    public void emptyOrNullResultIsNotCached() {
        DodoHomeCache cache = new DodoHomeCache();
        assertNull(cache.get(() -> "", 1_000L));
        assertEquals(1, cache.failures());
        assertNull(cache.peek());
        assertEquals("raw", cache.get(() -> "raw", 1_001L));
        assertEquals("raw", cache.peek());
        assertEquals(1, cache.failures());
    }

    @Test
    public void loaderExceptionTreatedAsFailure() {
        DodoHomeCache cache = new DodoHomeCache();
        assertNull(cache.get(() -> {
            throw new IllegalStateException("boom");
        }, 1_000L));
        assertEquals(1, cache.failures());
        assertEquals(1, cache.misses());
        assertFalse(cache.isValid(1_001L));
    }

    @Test
    public void staleSnapshotNotReturnedWhenReloadFails() {
        DodoHomeCache cache = new DodoHomeCache(1_000L);
        assertEquals("first", cache.get(() -> "first", 1_000L));
        // 过期后加载失败：必须返回 null，而不是把旧 limit/curCollection 当新数据
        assertNull(cache.get(() -> null, 3_000L));
        assertEquals("first", cache.peek());
        assertFalse(cache.isValid(3_000L));
    }

    @Test
    public void putMakesSnapshotValidWithoutLoading() {
        DodoHomeCache cache = new DodoHomeCache(10_000L);
        AtomicInteger calls = new AtomicInteger();
        cache.put("prefetched", 5_000L);
        assertTrue(cache.isValid(5_000L));
        assertFalse(cache.isValid(15_000L));
        assertEquals("prefetched", cache.get(() -> {
            calls.incrementAndGet();
            return "should-not-be-used";
        }, 6_000L));
        assertEquals(0, calls.get());
    }

    @Test
    public void zeroTtlAlwaysReloads() {
        DodoHomeCache cache = new DodoHomeCache(0L);
        AtomicInteger calls = new AtomicInteger();
        DodoHomeCache.Loader loader = () -> "r" + calls.incrementAndGet();
        assertEquals("r1", cache.get(loader, 1_000L));
        assertEquals("r2", cache.get(loader, 1_000L));
        assertFalse(cache.isValid(1_000L));
        assertEquals(2, calls.get());
    }

    @Test
    public void resetStatsClearsCountersOnly() {
        DodoHomeCache cache = new DodoHomeCache();
        cache.get(() -> "x", 1_000L);
        cache.invalidate();
        cache.get(() -> "", 2_000L);
        assertEquals(2, cache.misses());
        assertEquals(1, cache.failures());
        assertEquals(1, cache.invalidations());
        cache.resetStats();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(0, cache.failures());
        assertEquals(0, cache.invalidations());
    }
}
