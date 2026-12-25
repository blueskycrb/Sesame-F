package io.github.daqinshihuang.sesame.model.task.antOrchard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class AntOrchardAdRiskTest {

    @Test
    public void stopsWhenServerMarksCheatingTraffic() throws Exception {
        JSONObject response = new JSONObject()
                .put("errorMsg", "this is a cheating traffic")
                .put("playingResult", new JSONObject());

        assertTrue(AntOrchard.isAdRiskRejected(response));
    }

    @Test
    public void normalAdResponseCanContinue() throws Exception {
        assertFalse(AntOrchard.isAdRiskRejected(
                new JSONObject().put("playingResult", new JSONObject())));
    }
}
