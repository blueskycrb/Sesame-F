package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.Test;

public class SettingsFunctionPolicyTest {

    @Test
    public void cooldownRemainNeverRoundsUpToMinute() {
        assertEquals("即将结束", SettingsFunctionPolicy.cooldownRemainText(0L));
        assertEquals("即将结束", SettingsFunctionPolicy.cooldownRemainText(-100L));
        assertEquals("不足 1 分钟", SettingsFunctionPolicy.cooldownRemainText(1L));
        assertEquals("不足 1 分钟", SettingsFunctionPolicy.cooldownRemainText(59_999L));
        assertEquals("还剩 1 分钟", SettingsFunctionPolicy.cooldownRemainText(60_000L));
        assertEquals("还剩 2 分钟", SettingsFunctionPolicy.cooldownRemainText(125_000L));
    }

    @Test
    public void clampDaysKeepsSliderRange() {
        assertEquals(1, SettingsFunctionPolicy.clampDays(-5));
        assertEquals(1, SettingsFunctionPolicy.clampDays(0));
        assertEquals(7, SettingsFunctionPolicy.clampDays(7));
        assertEquals(30, SettingsFunctionPolicy.clampDays(30));
        assertEquals(30, SettingsFunctionPolicy.clampDays(999));
        assertFalse(SettingsFunctionPolicy.isDaysWithinRange(0));
        assertTrue(SettingsFunctionPolicy.isDaysWithinRange(1));
        assertTrue(SettingsFunctionPolicy.isDaysWithinRange(30));
        assertFalse(SettingsFunctionPolicy.isDaysWithinRange(31));
    }

    @Test
    public void normalizeQueryAndTexts() {
        assertEquals("", SettingsFunctionPolicy.normalizeQuery(null));
        assertEquals("", SettingsFunctionPolicy.normalizeQuery("   "));
        assertEquals("张三", SettingsFunctionPolicy.normalizeQuery("  张三  "));
        assertTrue(SettingsFunctionPolicy.friendDeleteSentText("").contains("该好友"));
        assertTrue(SettingsFunctionPolicy.friendDeleteSentText("李四").contains("李四"));
        assertEquals("正在统计光盘行动图片…", SettingsFunctionPolicy.dishCountText(null));
        assertEquals("当前没有光盘行动图片，无需清空。", SettingsFunctionPolicy.dishCountText(0));
        assertEquals("确认清空 3 组光盘行动图片？", SettingsFunctionPolicy.dishCountText(3));
        assertTrue(SettingsFunctionPolicy.clearCooldownsConfirmText().contains("限流"));
    }

    @Test
    public void safeStartSwallowsThrowableAndRunsAction() {
        AtomicInteger calls = new AtomicInteger();
        assertTrue(SettingsFunctionPolicy.safeStart(calls::incrementAndGet));
        assertEquals(1, calls.get());
        assertFalse(SettingsFunctionPolicy.safeStart(null));
        assertFalse(SettingsFunctionPolicy.safeStart(() -> { throw new IllegalStateException("boom"); }));
    }

    @Test
    public void activityAliveGuard() {
        assertTrue(SettingsFunctionPolicy.isActivityAlive(false, false));
        assertFalse(SettingsFunctionPolicy.isActivityAlive(true, false));
        assertFalse(SettingsFunctionPolicy.isActivityAlive(false, true));
        assertFalse(SettingsFunctionPolicy.isActivityAlive(true, true));
    }
}
