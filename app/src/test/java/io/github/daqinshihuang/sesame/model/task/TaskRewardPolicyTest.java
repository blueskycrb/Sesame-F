package io.github.daqinshihuang.sesame.model.task;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.json.JSONObject;
import org.junit.Test;

public class TaskRewardPolicyTest {

    @Test
    public void statusNormalizationHandlesAliasesAndUnknown() {
        assertEquals("TO_RECEIVE", TaskRewardPolicy.normalizeStatus(" to_receive "));
        assertEquals("", TaskRewardPolicy.normalizeStatus(null));
        assertTrue(TaskRewardPolicy.isClaimable("FINISHED"));
        assertTrue(TaskRewardPolicy.isClaimable("TO_RECEIVE"));
        assertTrue(TaskRewardPolicy.isClaimable("can_receive"));
        assertFalse(TaskRewardPolicy.isClaimable("TODO"));
        assertFalse(TaskRewardPolicy.isClaimable("SOMETHING_NEW"));
    }

    @Test
    public void terminalCoversReceivedAndExpiredOnly() {
        assertTrue(TaskRewardPolicy.isTerminal("RECEIVED"));
        assertTrue(TaskRewardPolicy.isTerminal("RECEIVE_SUCCESS"));
        assertTrue(TaskRewardPolicy.isTerminal("EXPIRED"));
        assertTrue(TaskRewardPolicy.isTerminal(" INVALID "));
        assertTrue(TaskRewardPolicy.isReceived("RECEIVED"));
        assertTrue(TaskRewardPolicy.isClosed("closed"));
        assertFalse(TaskRewardPolicy.isTerminal("TODO"));
        assertFalse(TaskRewardPolicy.isTerminal("FINISHED"));
        assertFalse(TaskRewardPolicy.isTerminal("TO_RECEIVE"));
    }

    @Test
    public void promoActionsFollowsStateMachine() {
        assertEquals(2, TaskRewardPolicy.promoActions("NONE_SIGNUP").length);
        assertEquals("signup", TaskRewardPolicy.promoActions("NONE_SIGNUP")[0]);
        assertEquals("send", TaskRewardPolicy.promoActions("NONE_SIGNUP")[1]);
        assertEquals(1, TaskRewardPolicy.promoActions("SIGNUP_COMPLETE").length);
        assertEquals("send", TaskRewardPolicy.promoActions("SIGNUP_COMPLETE")[0]);
        assertEquals(1, TaskRewardPolicy.promoActions("TO_RECEIVE").length);
        assertEquals("receive", TaskRewardPolicy.promoActions("TO_RECEIVE")[0]);
        assertEquals(0, TaskRewardPolicy.promoActions("UNKNOWN").length);
        assertEquals(0, TaskRewardPolicy.promoActions(null).length);
        assertTrue(TaskRewardPolicy.isPromoSubmitAction("signup"));
        assertTrue(TaskRewardPolicy.isPromoSubmitAction("send"));
        assertFalse(TaskRewardPolicy.isPromoSubmitAction("receive"));
        assertTrue(TaskRewardPolicy.isPromoAction("receive"));
        assertFalse(TaskRewardPolicy.isPromoAction("other"));
    }

    @Test
    public void flagsAreSanitizedAndStable() {
        assertEquals("taskReward::claim::orchard::a_b_c",
                TaskRewardPolicy.claimFlag("orchard", "a b/c"));
        assertEquals("taskReward::daily::forest::CommonSign",
                TaskRewardPolicy.dailyFlag("forest", "CommonSign"));
        assertTrue(TaskRewardPolicy.claimFlag("orchard", "").endsWith("::unknown"));
        assertTrue(TaskRewardPolicy.cleanPart("x/y").indexOf('/') < 0);
        assertEquals(48, TaskRewardPolicy.cleanPart(repeat("a", 80)).length());
    }

    @Test
    public void displayTitleCleansControlCharsAndTruncates() {
        assertEquals("任务A", TaskRewardPolicy.displayTitle("  任务A\n", "id"));
        assertEquals("任务A", TaskRewardPolicy.displayTitle("任务\tA", "id"));
        assertEquals("id-1", TaskRewardPolicy.displayTitle("  ", "id-1"));
        assertEquals("未命名任务", TaskRewardPolicy.displayTitle(null, null));
        assertEquals(TaskRewardPolicy.TITLE_MAX,
                TaskRewardPolicy.displayTitle(repeat("长", 40), "id").length());
    }

    @Test
    public void isSignedAcceptsCommonBooleanForms() {
        assertTrue(TaskRewardPolicy.isSigned(Boolean.TRUE));
        assertTrue(TaskRewardPolicy.isSigned("true"));
        assertTrue(TaskRewardPolicy.isSigned("Y"));
        assertTrue(TaskRewardPolicy.isSigned("1"));
        assertTrue(TaskRewardPolicy.isSigned("signed"));
        assertFalse(TaskRewardPolicy.isSigned(Boolean.FALSE));
        assertFalse(TaskRewardPolicy.isSigned("false"));
        assertFalse(TaskRewardPolicy.isSigned(null));
    }

    @Test
    public void parseObjectNeverThrows() {
        assertNull(TaskRewardPolicy.parseObject(null));
        assertNull(TaskRewardPolicy.parseObject("   "));
        assertNull(TaskRewardPolicy.parseObject("not-json"));
        JSONObject object = TaskRewardPolicy.parseObject("{\"a\":1}");
        assertNotNull(object);
        assertEquals(1, object.optInt("a"));
    }

    private static String repeat(String s, int n) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < n; i++) {
            builder.append(s);
        }
        return builder.toString();
    }
}
