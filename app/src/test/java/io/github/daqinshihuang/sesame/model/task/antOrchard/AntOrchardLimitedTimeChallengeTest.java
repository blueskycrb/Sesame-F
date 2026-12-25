package io.github.daqinshihuang.sesame.model.task.antOrchard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

public class AntOrchardLimitedTimeChallengeTest {

    @Test
    public void parsesChallengeFromSubplotExtendString() throws Exception {
        JSONObject challengeData = new JSONObject()
                .put("currentRound", 1)
                .put("limitedTimeChallengeTasks", new JSONArray().put(new JSONObject()
                        .put("taskId", "GROUP_1_STEP_1")
                        .put("taskStatus", "FINISHED")
                        .put("ongoing", true)
                        .put("awardCount", 1000)));
        JSONObject root = new JSONObject().put("subplotsActivityList", new JSONArray()
                .put(new JSONObject().put("activityType", "WISH").put("extend", "{}"))
                .put(new JSONObject().put("activityType", "LIMITED_TIME_CHALLENGE")
                        .put("extend", challengeData.toString())));

        JSONObject challenge = AntOrchard.findLimitedTimeChallenge(root);

        assertEquals(1, challenge.getInt("currentRound"));
        JSONObject round = challenge.getJSONArray("limitedTimeChallengeTasks").getJSONObject(0);
        assertEquals("GROUP_1_STEP_1", round.getString("taskId"));
        assertEquals("FINISHED", round.getString("taskStatus"));
        assertEquals(true, round.getBoolean("ongoing"));
    }

    @Test
    public void parsesChallengeFromSubplotExtendObject() throws Exception {
        JSONObject challengeData = new JSONObject().put("currentRound", 2);
        JSONObject root = new JSONObject().put("subplotsActivityList", new JSONArray().put(
                new JSONObject().put("activityType", "LIMITED_TIME_CHALLENGE").put("extend", challengeData)));

        assertEquals(2, AntOrchard.findLimitedTimeChallenge(root).getInt("currentRound"));
    }

    @Test
    public void keepsDirectShapeAndRejectsMissingChallenge() throws Exception {
        JSONObject direct = new JSONObject().put("limitedTimeChallenge", new JSONObject().put("currentRound", 3));
        assertEquals(3, AntOrchard.findLimitedTimeChallenge(direct).getInt("currentRound"));

        assertNull(AntOrchard.findLimitedTimeChallenge(new JSONObject().put("subplotsActivityList", new JSONArray())));
    }
}
