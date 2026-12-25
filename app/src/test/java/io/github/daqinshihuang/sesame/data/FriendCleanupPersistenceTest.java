package io.github.daqinshihuang.sesame.data;

import io.github.daqinshihuang.sesame.model.task.friend.FriendCleanupModel;
import io.github.daqinshihuang.sesame.util.JsonUtil;
import org.junit.Test;
import java.util.*;
import java.lang.reflect.Field;
import static org.junit.Assert.*;

public class FriendCleanupPersistenceTest {
    @Test public void returnAndReopen() throws Exception {
        Field registry = Model.class.getDeclaredField("modelConfigMap");
        registry.setAccessible(true);
        Map<String, ModelConfig> models = (Map<String, ModelConfig>) registry.get(null);
        ModelConfig cleanup = new ModelConfig(new FriendCleanupModel());
        ModelConfig previous = models.put(cleanup.getCode(), cleanup);
        try {
            ConfigV2 config = new ConfigV2();
            config.setModelFieldsMap(null);
            ModelFields fields = cleanup.getFields();
            fields.get("enable").setObjectValue(true);
            fields.get("shieldEnable").setObjectValue(true);
            fields.get("shieldHours").setObjectValue(48);
            fields.get("whiteList").setObjectValue(Collections.singleton("test-friend"));
            String saved = config.toSaveStr();
            assertTrue(saved.contains("FriendCleanupModel"));
            config.setModelFieldsMap(null);
            JsonUtil.readerForUpdating(config).readValue(ConfigV2.migrateModelConfigJson(saved));
            assertEquals(true, fields.get("enable").getValue());
            assertEquals(true, fields.get("shieldEnable").getValue());
            assertEquals(48, fields.get("shieldHours").getValue());
            assertEquals(Collections.singleton("test-friend"), fields.get("whiteList").getValue());
            assertEquals(0, config.applyOverlayValues("{\"modelFieldsMap\":{\"Other\":{\"enable\":{\"value\":false}}}}"));
            assertEquals(true, fields.get("enable").getValue());
            assertEquals(1, config.applyOverlayValues("{\"modelFieldsMap\":{\"FriendCleanupModel\":{\"keepMin\":{\"value\":35}}}}"));
            assertEquals(35, fields.get("keepMin").getValue());
            assertEquals(true, fields.get("enable").getValue());
            assertEquals(48, fields.get("shieldHours").getValue());
            assertEquals(Collections.singleton("test-friend"), fields.get("whiteList").getValue());
            assertEquals(3, config.applyOverlayValues("{\"modelFieldsMap\":{\"FriendCleanupModel\":{"
                    + "\"shieldEnable\":{\"value\":false},\"maxPerDay\":{\"value\":0},"
                    + "\"whiteList\":{\"value\":[]},\"enable\":{\"value\":null}}}}"));
            assertEquals(false, fields.get("shieldEnable").getValue());
            assertEquals(Collections.emptySet(), fields.get("whiteList").getValue());
            assertEquals(true, fields.get("enable").getValue());
            config.setModelFieldsMap(null);
            JsonUtil.readerForUpdating(config).readValue(saved);
            assertEquals(Collections.singleton("test-friend"), fields.get("whiteList").getValue());
            assertEquals(true, fields.get("shieldEnable").getValue());
        } finally {
            if (previous == null) models.remove(cleanup.getCode());
            else models.put(cleanup.getCode(), previous);
        }
    }
}
