package io.github.daqinshihuang.sesame.model.task.antSports;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class AntSportsTaskCenterTest {

    @Test
    public void explicitNonRetryableFailureStopsDailyAttempts() throws Exception {
        JSONObject response = new JSONObject("{\"success\":false,\"errorCode\":\"CAMP_TRIGGER_ERROR\",\"retryable\":false}");

        assertTrue(AntSports.isTerminalTaskCenterError(response));
    }

    @Test
    public void retryableFailureDoesNotStopDailyAttempts() throws Exception {
        JSONObject response = new JSONObject("{\"success\":false,\"errorCode\":\"CAMP_TRIGGER_ERROR\",\"retryable\":true}");

        assertFalse(AntSports.isTerminalTaskCenterError(response));
    }

    @Test
    public void serverBusyRemainsRetryableDespiteFalseFlag() throws Exception {
        JSONObject response = new JSONObject("{\"success\":false,\"resultCode\":\"102\",\"memo\":\"服务器正在开小差\",\"retryable\":false}");

        assertFalse(AntSports.isTerminalTaskCenterError(response));
    }
}
