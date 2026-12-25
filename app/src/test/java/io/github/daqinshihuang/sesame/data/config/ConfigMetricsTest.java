package io.github.daqinshihuang.sesame.data.config;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class ConfigMetricsTest {

    @Before
    public void setUp() {
        ConfigMetrics.reset();
    }

    @Test
    public void countersIncrement() {
        ConfigMetrics.onLoad();
        ConfigMetrics.onLoadSyncReuse();
        ConfigMetrics.onAppSave();
        ConfigMetrics.onAppSaveSkipped();
        ConfigMetrics.onV2Save();
        ConfigMetrics.onV2SaveSkipped();
        ConfigMetrics.onPreloadLoad();
        ConfigMetrics.onPreloadSkip();
        ConfigMetrics.onMigration(3);
        ConfigMetrics.onSearch(2);
        ConfigMetrics.onSearch(0);

        assertEquals(1, ConfigMetrics.loads());
        assertEquals(1, ConfigMetrics.loadSyncReuse());
        assertEquals(1, ConfigMetrics.appSaves());
        assertEquals(1, ConfigMetrics.appSaveSkipped());
        assertEquals(1, ConfigMetrics.v2Saves());
        assertEquals(1, ConfigMetrics.v2SaveSkipped());
        assertEquals(1, ConfigMetrics.preloadLoads());
        assertEquals(1, ConfigMetrics.preloadSkipped());
        assertEquals(1, ConfigMetrics.migrations());
        assertEquals(2, ConfigMetrics.searches());
        assertEquals(2, ConfigMetrics.searchHits());
    }

    @Test
    public void summaryContainsAllCounters() {
        ConfigMetrics.onLoad();
        ConfigMetrics.onV2SaveSkipped();
        String summary = ConfigMetrics.summary();
        assertTrue(summary.contains("loads=1"));
        assertTrue(summary.contains("v2Skipped=1"));
        assertTrue(summary.startsWith("config{"));
        assertTrue(summary.endsWith("}"));
    }

    @Test
    public void resetClearsCounters() {
        ConfigMetrics.onLoad();
        ConfigMetrics.reset();
        assertEquals(0, ConfigMetrics.loads());
        assertEquals(0, ConfigMetrics.searchHits());
    }
}
