package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SelectionPagePolicyTest {

    @Test
    public void hostCommandAndSingleKey() {
        assertNull(SelectionPagePolicy.hostCommand(null));
        assertEquals("reloadConfig", SelectionPagePolicy.hostCommand("global"));
        assertEquals("restart", SelectionPagePolicy.hostCommand("2088xxxx"));
        assertNull(SelectionPagePolicy.hostTargetUserId("global"));
        assertEquals("2088xxxx", SelectionPagePolicy.hostTargetUserId("2088xxxx"));
        assertNull(SelectionPagePolicy.hostTargetUserId(null));
        assertFalse(SelectionPagePolicy.needsRestart("global"));
        assertTrue(SelectionPagePolicy.needsRestart("2088xxxx"));
        assertFalse(SelectionPagePolicy.needsRestart(null));

        assertFalse(SelectionPagePolicy.shouldWriteSingleKey(null));
        assertFalse(SelectionPagePolicy.shouldWriteSingleKey("  "));
        assertTrue(SelectionPagePolicy.shouldWriteSingleKey("1001"));
    }

    @Test
    public void cooldownAndListHelpers() {
        long now = 10_000L;
        assertFalse(SelectionPagePolicy.isCoolingDown(0L, now));
        assertTrue(SelectionPagePolicy.isCoolingDown(8_500L, now)); // 1.5s ago
        assertFalse(SelectionPagePolicy.isCoolingDown(7_000L, now)); // 3s ago
        assertEquals(2L, SelectionPagePolicy.cooldownRemainingSeconds(8_500L, now));
        assertEquals(1L, SelectionPagePolicy.cooldownRemainingSeconds(8_000L, now));
        assertTrue(SelectionPagePolicy.coolingToast(8_500L, now).contains("2 秒"));
        assertTrue(SelectionPagePolicy.exchangeSentToast("咖啡").contains("咖啡"));
        assertEquals("已选 2 / 共 34", SelectionPagePolicy.countSummary(2, 34));
        assertTrue(SelectionPagePolicy.emptySelectedHint().contains("勾选"));

        assertTrue(SelectionPagePolicy.matchesSearch("咖啡", "咖啡券（100积分 · 10点）", "x1"));
        assertTrue(SelectionPagePolicy.matchesSearch("COFFEE", "咖啡券", "x1", "Coffee Coupon"));
        assertTrue(SelectionPagePolicy.matchesSearch("x1", "咖啡券", "x1"));
        assertFalse(SelectionPagePolicy.matchesSearch("电影", "咖啡券", "x1", "Coffee Coupon"));
        assertTrue(SelectionPagePolicy.matchesSearch("", "咖啡券", "x1"));
    }
}
