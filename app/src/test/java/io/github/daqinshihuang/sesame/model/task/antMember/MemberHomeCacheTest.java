package io.github.daqinshihuang.sesame.model.task.antMember;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MemberHomeCacheTest {

    @Test
    public void firstGetLoadsAndSecondGetHitsUntilExpired() {
        MemberHomeCache cache = new MemberHomeCache(1000L);
        AtomicInteger loads = new AtomicInteger();
        MemberHomeCache.Loader loader = () -> "raw-" + loads.incrementAndGet();

        assertEquals("raw-1", cache.get("home", loader, 0L));
        assertEquals("raw-1", cache.get("home", loader, 500L));
        assertEquals(1, loads.get());
        assertEquals(1, cache.hits());
        assertEquals(1, cache.misses());

        assertEquals("raw-2", cache.get("home", loader, 1000L));
        assertEquals(2, loads.get());
    }

    @Test
    public void keysAreIsolated() {
        MemberHomeCache cache = new MemberHomeCache();
        assertEquals("A", cache.get("a", () -> "A", 0L));
        assertEquals("B", cache.get("b", () -> "B", 0L));
        assertEquals("A", cache.get("a", () -> "X", 1L));
        assertEquals(2, cache.size());
    }

    @Test
    public void emptyOrNullResultIsNotCached() {
        MemberHomeCache cache = new MemberHomeCache();
        AtomicInteger loads = new AtomicInteger();
        assertNull(cache.get("k", () -> {
            loads.incrementAndGet();
            return "";
        }, 0L));
        assertNull(cache.get("k", () -> {
            loads.incrementAndGet();
            return "   ";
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
    public void loaderExceptionIsTreatedAsFailure() {
        MemberHomeCache cache = new MemberHomeCache();
        assertNull(cache.get("k", () -> {
            throw new IllegalStateException("boom");
        }, 0L));
        assertEquals(1, cache.failures());
        assertEquals("ok", cache.get("k", () -> "ok", 0L));
        assertEquals(1, cache.size());
    }

    @Test
    public void nullLoaderDoesNotThrow() {
        MemberHomeCache cache = new MemberHomeCache();
        assertNull(cache.get("k", null, 0L));
        assertEquals(1, cache.failures());
    }

    @Test
    public void putRejectsBlankAndServesExisting() {
        MemberHomeCache cache = new MemberHomeCache();
        cache.put("k", "", 0L);
        cache.put("k", "  ", 0L);
        assertEquals(0, cache.size());
        cache.put("k", "v", 0L);
        assertEquals("v", cache.peek("k"));
        assertEquals("v", cache.get("k", () -> "other", 10L));
    }

    @Test
    public void invalidateRemovesSingleKeyAndInvalidateAllClears() {
        MemberHomeCache cache = new MemberHomeCache();
        cache.put("home", "h", 0L);
        cache.put("goldTicketHome", "g", 0L);
        cache.invalidate("home");
        assertNull(cache.peek("home"));
        assertEquals("g", cache.peek("goldTicketHome"));
        cache.invalidateAll();
        assertEquals(0, cache.size());
        assertEquals(2, cache.invalidations());
    }

    @Test
    public void invalidatePrefixClearsCertPages() {
        MemberHomeCache cache = new MemberHomeCache();
        cache.put(MemberHomeCache.PREFIX_CERT_PAGE + "1:8", "p1", 0L);
        cache.put(MemberHomeCache.PREFIX_CERT_PAGE + "2:8", "p2", 0L);
        cache.put(MemberHomeCache.KEY_MEMBER_HOME, "home", 0L);
        cache.invalidatePrefix(MemberHomeCache.PREFIX_CERT_PAGE);
        assertNull(cache.peek(MemberHomeCache.PREFIX_CERT_PAGE + "1:8"));
        assertNull(cache.peek(MemberHomeCache.PREFIX_CERT_PAGE + "2:8"));
        assertEquals("home", cache.peek(MemberHomeCache.KEY_MEMBER_HOME));
    }

    @Test
    public void zeroTtlNeverHits() {
        MemberHomeCache cache = new MemberHomeCache(0L);
        AtomicInteger loads = new AtomicInteger();
        assertEquals("v1", cache.get("k", () -> "v" + loads.incrementAndGet(), 0L));
        assertEquals("v2", cache.get("k", () -> "v" + loads.incrementAndGet(), 0L));
        assertEquals(2, loads.get());
    }

    @Test
    public void resetStatsKeepsEntries() {
        MemberHomeCache cache = new MemberHomeCache();
        cache.put("k", "v", 0L);
        cache.get("k", () -> "x", 1L);
        assertEquals(1, cache.hits());
        cache.resetStats();
        assertEquals(0, cache.hits());
        assertEquals(0, cache.misses());
        assertEquals(1, cache.size());
    }

    @Test
    public void validityWindowBoundary() {
        MemberHomeCache cache = new MemberHomeCache(100L);
        cache.put("k", "v", 1000L);
        assertTrue(cache.isValid("k", 1099L));
        assertFalse(cache.isValid("k", 1100L));
        assertFalse(cache.isValid("missing", 1000L));
    }
}
