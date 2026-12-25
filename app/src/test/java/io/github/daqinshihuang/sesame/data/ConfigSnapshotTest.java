package io.github.daqinshihuang.sesame.data;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.junit.Test;
import static org.junit.Assert.*;

public class ConfigSnapshotTest {
    public static class Settings {
        public boolean enabled = true;
        public int days = 7;
    }

    @Test public void invalidFileNeverPartiallyUpdatesLiveSettings() {
        Settings live = new Settings();
        for (String json : new String[]{"", "  ", "null", "[]", "{\"enabled\":false,",
                "{\"enabled\":false,\"days\":{}}", "{\"enabled\":false}{}"}) {
            assertThrows(IOException.class, () -> ConfigSnapshot.apply(new ObjectMapper(), json, live));
            assertTrue(live.enabled);
            assertEquals(7, live.days);
        }
    }

    @Test public void nextValidChangeAppliesWithoutResettingMissingFields() throws Exception {
        Settings live = new Settings();
        ObjectMapper mapper = new ObjectMapper();
        assertThrows(IOException.class, () -> ConfigSnapshot.apply(mapper, "", live));
        ConfigSnapshot.apply(mapper, "{\"enabled\":false}", live);
        assertFalse(live.enabled);
        assertEquals(7, live.days);
    }
}
