package io.github.daqinshihuang.sesame.data;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;
import java.io.IOException;
import static org.junit.Assert.*;

public class ConfigKeyPreserverTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test public void retainUnregisteredKeysAndRespectLocalChanges() throws Exception {
        String old = "{\"extra\":3,\"modelFieldsMap\":{\"Auth\":{\"autoRefresh\":{\"value\":true}},"
                + "\"AntMember\":{\"memberPointExchangeSecKill\":{\"value\":true},"
                + "\"memberPointExchangeSecKillTimes\":{\"value\":\"12:00\"},\"list\":{\"value\":[1]}}}}";
        String edited = "{\"modelFieldsMap\":{\"AntMember\":{\"list\":{\"value\":[]}}}}";
        String merged = ConfigKeyPreserver.merge(mapper, old, edited);
        JsonNode next = mapper.readTree(merged);
        assertEquals(3, next.path("extra").intValue());
        assertTrue(next.at("/modelFieldsMap/Auth/autoRefresh/value").asBoolean());
        assertTrue(next.at("/modelFieldsMap/AntMember/memberPointExchangeSecKill/value").asBoolean());
        assertEquals("12:00", next.at("/modelFieldsMap/AntMember/memberPointExchangeSecKillTimes/value").asText());
        assertEquals(0, next.at("/modelFieldsMap/AntMember/list/value").size());
        assertEquals(merged, ConfigKeyPreserver.merge(mapper, old, merged));
    }

    public static class LocalSettings { public String known; }

    @Test public void doNotRestoreAnExplicitlyClearedKnownProperty() throws Exception {
        String saved = ConfigKeyPreserver.keepExtensions(mapper,
                "{\"known\":\"old\",\"futureSwitch\":true}", "{}", LocalSettings.class);
        assertFalse(mapper.readTree(saved).has("known"));
        assertTrue(mapper.readTree(saved).path("futureSwitch").asBoolean());
    }

    @Test public void refuseBrokenSource() {
        for (String broken : new String[]{"", "{", "null", "[]", "{}{}"}) {
            assertThrows(IOException.class, () -> ConfigKeyPreserver.merge(mapper, broken, "{}"));
        }
    }
}
