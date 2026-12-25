package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class ThemeWriteBatchTest {

    @Test
    public void coalescesByKeyKeepingLastValue() {
        ThemeWriteBatch batch = new ThemeWriteBatch();
        batch.putInt("font:classic", 110);
        batch.putInt("font:classic", 120);
        batch.putString("setting:classic|monet", "true");
        assertEquals(2, batch.size());
        Map<String, Object> drained = batch.drain();
        assertEquals(Integer.valueOf(120), drained.get("font:classic"));
        assertEquals("true", drained.get("setting:classic|monet"));
    }

    @Test
    public void drainClearsPending() {
        ThemeWriteBatch batch = new ThemeWriteBatch();
        batch.putInt("a", 1);
        assertEquals(1, batch.drain().size());
        assertTrue(batch.isEmpty());
        assertEquals(0, batch.drain().size());
    }

    @Test
    public void removeOverridesPendingPutAndViceVersa() {
        ThemeWriteBatch batch = new ThemeWriteBatch();
        batch.putString("k", "v");
        batch.remove("k");
        Map<String, Object> removed = batch.drain();
        assertTrue(removed.containsKey("k"));
        assertNull(removed.get("k"));
        batch.remove("k");
        batch.putString("k", "v2");
        assertEquals("v2", batch.drain().get("k"));
    }

    @Test
    public void reportsWhetherValueChanged() {
        ThemeWriteBatch batch = new ThemeWriteBatch();
        assertTrue(batch.putInt("a", 1));
        assertFalse(batch.putInt("a", 1));
        assertTrue(batch.putInt("a", 2));
        assertTrue(batch.putString("s", "x"));
        assertFalse(batch.putString("s", "x"));
        assertTrue(batch.remove("s"));
        assertFalse(batch.remove("s"));
        assertFalse(batch.putString("s", null));
    }

    @Test
    public void nullStringMapsToRemoveAndNullKeyIgnored() {
        ThemeWriteBatch batch = new ThemeWriteBatch();
        assertFalse(batch.putString(null, "x"));
        assertFalse(batch.putInt(null, 1));
        assertFalse(batch.remove(null));
        batch.putString("s", "x");
        batch.putString("s", null);
        Map<String, Object> out = batch.drain();
        assertTrue(out.containsKey("s"));
        assertNull(out.get("s"));
    }

    @Test
    public void discardDropsPending() {
        ThemeWriteBatch batch = new ThemeWriteBatch();
        batch.putInt("a", 1);
        batch.discard();
        assertTrue(batch.isEmpty());
    }

    @Test
    public void drainIsSnapshot() {
        ThemeWriteBatch batch = new ThemeWriteBatch();
        batch.putInt("a", 1);
        Map<String, Object> snapshot = new LinkedHashMap<>(batch.drain());
        batch.putInt("b", 2);
        assertEquals(1, snapshot.size());
        assertEquals(1, batch.size());
    }
}
