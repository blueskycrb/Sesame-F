package io.github.daqinshihuang.sesame.model.task.antOrchard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class AntOrchardAutoHarvestTest {

    @Test
    public void recognizesTeamAccountByOrchardResultCode() throws Exception {
        JSONObject response = new JSONObject("{\"success\":false,\"orchardResultCode\":\"AlreadyInTeamError\"}");

        assertTrue(AntOrchardAutoHarvest.isAlreadyInTeam(response));
    }

    @Test
    public void recognizesTeamAccountByResultCode() throws Exception {
        JSONObject response = new JSONObject("{\"success\":false,\"resultCode\":\"H54\"}");

        assertTrue(AntOrchardAutoHarvest.isAlreadyInTeam(response));
    }

    @Test
    public void otherFailuresDoNotDisableAutoPlant() throws Exception {
        JSONObject response = new JSONObject("{\"success\":false,\"resultCode\":\"102\"}");

        assertFalse(AntOrchardAutoHarvest.isAlreadyInTeam(response));
    }
}
