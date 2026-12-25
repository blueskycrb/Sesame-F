package io.github.daqinshihuang.sesame.model.task.antGame;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class GameSpecStorePolicyTest {

    private static GameSpec spec(String appId, String gid, String action, String channel, long learnedAt) {
        GameSpec s = new GameSpec();
        s.appId = appId;
        s.gid = gid;
        s.action = action;
        s.channel = channel;
        s.version = "1.0.0";
        s.host = GameSpec.DEFAULT_HOST;
        s.learnedAt = learnedAt;
        return s;
    }

    @Test
    public void isExpiredHonoursTtlAndLegacyZero() {
        long now = 2_000_000_000_000L;
        assertTrue(GameSpecStorePolicy.isExpired(null, now));
        // learnedAt=0 的旧文件不按 TTL 淘汰
        assertFalse(GameSpecStorePolicy.isExpired(spec("a", "g", "c", "ch", 0L), now));
        assertFalse(GameSpecStorePolicy.isExpired(spec("a", "g", "c", "ch", now - GameSpecStorePolicy.TTL_MS), now));
        assertTrue(GameSpecStorePolicy.isExpired(
                spec("a", "g", "c", "ch", now - GameSpecStorePolicy.TTL_MS - 1L), now));
    }

    @Test
    public void isUsableRequiresReplaySafeAndFresh() {
        long now = 2_000_000_000_000L;
        assertTrue(GameSpecStorePolicy.isUsable(spec("a", "g", "c", "ch", now), now));
        assertFalse(GameSpecStorePolicy.isUsable(null, now));
        // host 不是默认域 → replaySafe=false
        GameSpec badHost = spec("a", "g", "c", "ch", now);
        badHost.host = "evil.example.com";
        assertFalse(GameSpecStorePolicy.isUsable(badHost, now));
        // 缺 action
        assertFalse(GameSpecStorePolicy.isUsable(spec("a", "g", " ", "ch", now), now));
    }

    @Test
    public void shouldReplaceRules() {
        long now = 1_000L;
        GameSpec old = spec("a", "g", "c", "ch", now);
        assertTrue(GameSpecStorePolicy.shouldReplace(null, old));
        assertFalse(GameSpecStorePolicy.shouldReplace(old, null));
        assertTrue(GameSpecStorePolicy.shouldReplace(old, spec("a", "g", "c", "ch", now)));
        assertTrue(GameSpecStorePolicy.shouldReplace(old, spec("a", "g", "c", "ch", now + 1)));
        assertFalse(GameSpecStorePolicy.shouldReplace(old, spec("a", "g", "c", "ch", now - 1)));
        assertFalse(GameSpecStorePolicy.shouldReplace(old, spec("a", "g", "c", "ch", 0L)));
        GameSpec unsafe = spec("a", "g", "c", "ch", now + 10);
        unsafe.version = "";
        assertFalse(GameSpecStorePolicy.shouldReplace(old, unsafe));
    }

    @Test
    public void sanitizeFiltersInvalidAndExpired() {
        long now = 5_000_000_000_000L;
        GameSpec ok = spec("a1", "g1", "c1", "ch", now - 10);
        GameSpec badHost = spec("a2", "g2", "c2", "ch", now - 10);
        badHost.host = "other.host";
        GameSpec expired = spec("a3", "g3", "c3", "ch", now - GameSpecStorePolicy.TTL_MS - 5);
        List<GameSpec> out = GameSpecStorePolicy.sanitize(
                Arrays.asList(null, ok, badHost, expired), now, 10);
        assertEquals(1, out.size());
        assertSame(ok, out.get(0));
    }

    @Test
    public void sanitizeDeduplicatesByKeyKeepingNewest() {
        long now = 5_000_000_000_000L;
        GameSpec older = spec("a", "g", "c", "ch1", now - 100);
        GameSpec newer = spec("a", "g", "c", "ch2", now);
        GameSpec middle = spec("a", "g", "c", "ch3", now - 50);
        List<GameSpec> out = GameSpecStorePolicy.sanitize(Arrays.asList(older, middle, newer), now, 10);
        assertEquals(1, out.size());
        assertSame(newer, out.get(0));
        // key 不同（action 不同）不合并
        GameSpec otherAction = spec("a", "g", "c2", "ch", now - 1);
        assertEquals(2, GameSpecStorePolicy.sanitize(Arrays.asList(newer, otherAction), now, 10).size());
    }

    @Test
    public void sanitizeSortsByLearnedAtDescAndTruncates() {
        long now = 10_000L;
        GameSpec s1 = spec("a1", "g", "c", "ch", 100L);
        GameSpec s2 = spec("a2", "g", "c", "ch", 300L);
        GameSpec s3 = spec("a3", "g", "c", "ch", 200L);
        List<GameSpec> out = GameSpecStorePolicy.sanitize(Arrays.asList(s1, s2, s3), now, 2);
        assertEquals(2, out.size());
        assertSame(s2, out.get(0));
        assertSame(s3, out.get(1));
    }

    @Test
    public void sanitizeDefaultLimitCapsAtMaxSpecs() {
        long now = 10_000_000L;
        List<GameSpec> input = new ArrayList<>();
        for (int i = 0; i < GameSpecStorePolicy.MAX_SPECS + 20; i++) {
            input.add(spec("app" + i, "g", "c", "ch", 1_000_000L + i));
        }
        List<GameSpec> out = GameSpecStorePolicy.sanitize(input, now, 0);
        assertEquals(GameSpecStorePolicy.MAX_SPECS, out.size());
        // 保留 learnedAt 最新的一批
        assertEquals("app" + (GameSpecStorePolicy.MAX_SPECS + 19), out.get(0).appId);
        assertEquals("app20", out.get(out.size() - 1).appId);
    }

    @Test
    public void sanitizeReturnsNewListAndDoesNotMutateInput() {
        long now = 5_000_000_000_000L;
        List<GameSpec> input = new ArrayList<>();
        input.add(spec("a", "g", "c", "ch", now));
        List<GameSpec> out = GameSpecStorePolicy.sanitize(input, now, 10);
        input.clear();
        assertEquals(1, out.size());
        assertTrue(GameSpecStorePolicy.sanitize(null, now, 10).isEmpty());
        assertTrue(GameSpecStorePolicy.sanitize(Collections.<GameSpec>emptyList(), now, 10).isEmpty());
    }

    @Test
    public void matchPrefersChannelThenFallsBackToAppId() {
        long now = 5_000_000_000_000L;
        GameSpec farm = spec("app1", "g", "c", "nongchangleyuan", now);
        GameSpec bean = spec("app1", "g", "c", "goldenbean", now - 10);
        List<GameSpec> specs = Arrays.asList(farm, bean);
        assertSame(bean, GameSpecStorePolicy.match(specs, "app1", "goldenbean"));
        assertSame(farm, GameSpecStorePolicy.match(specs, "app1", "nongchangleyuan"));
        // 指定 channel 没命中：回退首个 appId 匹配项
        assertSame(farm, GameSpecStorePolicy.match(specs, "app1", "other"));
        // channel 为空/空白：直接取首个
        assertSame(farm, GameSpecStorePolicy.match(specs, "app1", null));
        assertSame(farm, GameSpecStorePolicy.match(specs, "app1", "  "));
        assertNull(GameSpecStorePolicy.match(specs, "app2", "goldenbean"));
        assertNull(GameSpecStorePolicy.match(specs, " ", "goldenbean"));
        assertNull(GameSpecStorePolicy.match(specs, null, "goldenbean"));
        assertNull(GameSpecStorePolicy.match(null, "app1", "goldenbean"));
    }

    @Test
    public void matchSkipsUnsafeSpecs() {
        long now = 5_000_000_000_000L;
        GameSpec unsafe = spec("app1", "g", "c", "ch", now);
        unsafe.host = "bad.host";
        GameSpec safe = spec("app1", "g", "c", "ch", now - 1);
        List<GameSpec> specs = Arrays.asList(unsafe, safe);
        assertSame(safe, GameSpecStorePolicy.match(specs, "app1", "ch"));
    }

    @Test
    public void matchSearchesAllSpecsNotOnlyHead() {
        long now = 5_000_000_000_000L;
        GameSpec a = spec("app1", "g", "c", "ch", now);
        GameSpec b = spec("app2", "g", "c", "ch", now - 1);
        assertSame(b, GameSpecStorePolicy.match(Arrays.asList(a, b), "app2", null));
    }

    @Test
    public void countUsableIgnoresExpired() {
        long now = 5_000_000_000_000L;
        GameSpec ok = spec("app1", "g", "c", "ch", now);
        GameSpec expired = spec("app2", "g", "c", "ch", now - GameSpecStorePolicy.TTL_MS - 1);
        assertEquals(1, GameSpecStorePolicy.countUsable(Arrays.asList(ok, expired), now));
        assertEquals(0, GameSpecStorePolicy.countUsable(null, now));
    }

    @Test
    public void ttlAndMaxSpecsConstantsAreReasonable() {
        assertEquals(64, GameSpecStorePolicy.MAX_SPECS);
        assertEquals(30L * 24L * 60L * 60L * 1000L, GameSpecStorePolicy.TTL_MS);
    }

    @Test
    public void matchResultIsNotNullForUsableSpec() {
        long now = 5_000_000_000_000L;
        GameSpec s = spec("app1", "g", "c", "ch", now);
        assertNotNull(GameSpecStorePolicy.match(Collections.singletonList(s), "app1", "ch"));
    }
}
