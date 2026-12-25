package io.github.daqinshihuang.sesame.model.task.antFarm;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class AntFarmSignTest {

    @Test
    public void prefersCurrentSignEntry() throws Exception {
        JSONObject current = new JSONObject().put("signKey", "today").put("signed", false);
        JSONObject data = signData("today",
                new JSONObject().put("signKey", "yesterday").put("signed", false), current);

        assertEquals("today", AntFarm.findSignEntry(data).getString("signKey"));
    }

    @Test
    public void fallsBackToUnsignedEntryWhenCurrentKeyDoesNotMatch() throws Exception {
        JSONObject data = signData("changed-key",
                new JSONObject().put("signKey", "old").put("signed", true),
                new JSONObject().put("signKey", "available").put("signed", false));

        assertEquals("available", AntFarm.findSignEntry(data).getString("signKey"));
    }

    @Test
    public void doesNotInventSignEntryWhenAllAreSigned() throws Exception {
        JSONObject data = signData("missing",
                new JSONObject().put("signKey", "old").put("signed", true));

        assertNull(AntFarm.findSignEntry(data));
    }

    private static JSONObject signData(String currentKey, JSONObject... entries) throws Exception {
        JSONArray list = new JSONArray();
        for (JSONObject entry : entries) {
            list.put(entry);
        }
        return new JSONObject().put("currentSignKey", currentKey).put("signList", list);
    }
}
