package io.github.daqinshihuang.sesame.model.task.antMember;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class MemberRiskCooldownTest {

    @Test
    public void consecutiveHitsEscalateFromOneHourToSixHours() {
        assertEquals(3600, MemberRiskCooldown.cooldownSeconds(1));
        assertEquals(7200, MemberRiskCooldown.cooldownSeconds(2));
        assertEquals(21600, MemberRiskCooldown.cooldownSeconds(3));
        assertEquals(21600, MemberRiskCooldown.cooldownSeconds(4));
        assertEquals(21600, MemberRiskCooldown.cooldownSeconds(Integer.MAX_VALUE));
    }

    @Test
    public void nonPositiveHitsUseFirstCooldown() {
        assertEquals(3600, MemberRiskCooldown.cooldownSeconds(0));
        assertEquals(3600, MemberRiskCooldown.cooldownSeconds(-3));
    }

    @Test
    public void nextHitsStartsAtOneAndSaturates() {
        assertEquals(1, MemberRiskCooldown.nextHits(0));
        assertEquals(1, MemberRiskCooldown.nextHits(-1));
        assertEquals(2, MemberRiskCooldown.nextHits(1));
        assertEquals(Integer.MAX_VALUE, MemberRiskCooldown.nextHits(Integer.MAX_VALUE));
    }

    @Test
    public void cooldownUsesWallClockAndExpiresAtDeadline() {
        long now = 1_800_000_000L;
        long deadline = MemberRiskCooldown.deadlineSeconds(now, 2);
        assertEquals(now + 7200L, deadline);
        assertTrue(MemberRiskCooldown.isCoolingDown(now, deadline));
        assertTrue(MemberRiskCooldown.isCoolingDown(now + 7199L, deadline));
        assertFalse(MemberRiskCooldown.isCoolingDown(now + 7200L, deadline));
        assertFalse(MemberRiskCooldown.isCoolingDown(now + 9000L, deadline));
        assertFalse("未写入冷却标记时不应处于冷却", MemberRiskCooldown.isCoolingDown(now, 0L));
    }

    @Test
    public void descriptionsAreHumanReadable() {
        assertEquals("1小时", MemberRiskCooldown.describeSeconds(3600));
        assertEquals("2小时", MemberRiskCooldown.describeSeconds(7200));
        assertEquals("6小时", MemberRiskCooldown.describeSeconds(21600));
        assertEquals("30分钟", MemberRiskCooldown.describeSeconds(1800));
        assertEquals("45秒", MemberRiskCooldown.describeSeconds(45));
        assertEquals("0秒", MemberRiskCooldown.describeSeconds(-1));
    }
}
