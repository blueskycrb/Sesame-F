package io.github.daqinshihuang.sesame.model.task.antFarm;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class AntFarmToolRetryTest {

    @Test
    public void detectsBigEaterStillEatingResponse() throws Exception {
        JSONObject response = new JSONObject()
                .put("resultCode", "311")
                .put("memo", "不要着急，还没吃完呢");

        assertTrue(AntFarm.isBigEaterStillEating(response));
    }

    @Test
    public void otherToolResponsesDoNotTriggerCooldown() throws Exception {
        assertFalse(AntFarm.isBigEaterStillEating(
                new JSONObject().put("resultCode", "SUCCESS")));
    }
}
