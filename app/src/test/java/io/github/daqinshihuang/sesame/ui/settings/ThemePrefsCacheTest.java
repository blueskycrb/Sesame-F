package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class ThemePrefsCacheTest {

    @Test
    public void firstLoadNeedsReloadAndClean() {
        ThemePrefsCache cache = new ThemePrefsCache();
        assertTrue(cache.shouldReload("classic|liquid"));
        assertTrue(cache.shouldClean("classic|liquid"));
        assertFalse(cache.isLoaded());
    }

    @Test
    public void sameSignatureSkipsReloadAndCleanup() {
        ThemePrefsCache cache = new ThemePrefsCache();
        String sig = "classic|liquid";
        cache.markReloaded(sig);
        assertTrue(cache.isLoaded());
        assertFalse(cache.shouldReload(sig));
        assertFalse(cache.shouldClean(sig));
    }

    @Test
    public void changedSignatureReloadsAndCleans() {
        ThemePrefsCache cache = new ThemePrefsCache();
        cache.markReloaded("classic|liquid");
        String next = "classic|liquid|imported:abc";
        assertTrue(cache.shouldReload(next));
        assertTrue(cache.shouldClean(next));
        cache.markReloaded(next);
        assertFalse(cache.shouldReload(next));
    }

    @Test
    public void invalidateForcesNextReload() {
        ThemePrefsCache cache = new ThemePrefsCache();
        cache.markReloaded("classic");
        cache.invalidate();
        assertFalse(cache.isLoaded());
        assertTrue(cache.shouldReload("classic"));
    }

    @Test
    public void nullSignatureNeedsReload() {
        ThemePrefsCache cache = new ThemePrefsCache();
        cache.markReloaded("classic");
        assertTrue(cache.shouldReload(null));
        assertTrue(cache.shouldClean(null));
    }
}
