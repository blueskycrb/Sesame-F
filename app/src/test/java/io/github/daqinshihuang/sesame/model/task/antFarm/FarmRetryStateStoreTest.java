package io.github.daqinshihuang.sesame.model.task.antFarm;

import org.junit.Test;

import static org.junit.Assert.*;

public class FarmRetryStateStoreTest {

    /** 内存 persister：模拟落盘，验证重启后能恢复。 */
    private static final class MemPersister implements FarmRetryStateStore.Persister {
        String data = "";
        int writeCount = 0;

        @Override
        public String read() {
            return data;
        }

        @Override
        public void write(String json) {
            data = json;
            writeCount++;
        }
    }

    @Test
    public void cooldownPersistsAcrossRestart() {
        MemPersister p = new MemPersister();
        FarmRetryStateStore store = new FarmRetryStateStore(p);
        String key = FarmRetryStateStore.key(FarmRetryStateStore.KEY_BIG_EATER, "uidA");
        assertFalse(store.inCooldown(key, 1_000L));
        store.markCooldown(key, 1_000L, FarmRetryStateStore.DEFAULT_COOLDOWN_MS);
        assertTrue(store.inCooldown(key, 1_000L + 60_000L));

        // 模拟进程重启：新 store 读同一 persister
        FarmRetryStateStore restarted = new FarmRetryStateStore(p);
        assertTrue(restarted.inCooldown(key, 1_000L + 60_000L));
        assertEquals(1, restarted.size());
    }

    @Test
    public void cooldownExpiresAndIsRemoved() {
        MemPersister p = new MemPersister();
        FarmRetryStateStore store = new FarmRetryStateStore(p);
        String key = FarmRetryStateStore.key(FarmRetryStateStore.KEY_BIG_EATER, "uidB");
        store.markCooldown(key, 1_000L, 10_000L);
        assertTrue(store.inCooldown(key, 5_000L));
        // 过期后 inCooldown 返回 false 并清理
        assertFalse(store.inCooldown(key, 20_000L));
        assertEquals(0, store.size());
    }

    @Test
    public void clearRemovesCooldown() {
        MemPersister p = new MemPersister();
        FarmRetryStateStore store = new FarmRetryStateStore(p);
        String key = FarmRetryStateStore.key(FarmRetryStateStore.KEY_BIG_EATER, "uidC");
        store.markCooldown(key, 1_000L, 10_000L);
        assertTrue(store.inCooldown(key, 2_000L));
        store.clear(key);
        assertFalse(store.inCooldown(key, 2_000L));
        assertEquals(0, store.size());
    }

    @Test
    public void keysAreIsolatedByPurposeAndAccount() {
        String a = FarmRetryStateStore.key(FarmRetryStateStore.KEY_BIG_EATER, "u1");
        String b = FarmRetryStateStore.key(FarmRetryStateStore.KEY_BIG_EATER, "u2");
        String c = FarmRetryStateStore.key("other", "u1");
        assertNotEquals(a, b);
        assertNotEquals(a, c);
        assertEquals("bigEater::u1", a);
    }

    @Test
    public void purgeExpiredRemovesAllStaleKeys() {
        MemPersister p = new MemPersister();
        FarmRetryStateStore store = new FarmRetryStateStore(p);
        store.markCooldown("k1", 100L, 10L);
        store.markCooldown("k2", 100L, 10L);
        store.markCooldown("k3", 100L, 10_000L);
        assertEquals(2, store.purgeExpired(1_000L));
        assertEquals(1, store.size());
    }

    @Test
    public void corruptPersisterDoesNotCrash() {
        FarmRetryStateStore.Persister bad = new FarmRetryStateStore.Persister() {
            @Override
            public String read() {
                return "not-json{{";
            }

            @Override
            public void write(String json) {
            }
        };
        FarmRetryStateStore store = new FarmRetryStateStore(bad);
        assertEquals(0, store.size());
    }
}
