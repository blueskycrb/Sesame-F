package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class TodayStatusPolicyTest {

    @Test
    public void statusTitlePriority() {
        assertEquals("宿主未响应", TodayStatusPolicy.statusTitle(false, false, false, "timeout", false));
        assertEquals("读取中…", TodayStatusPolicy.statusTitle(false, false, false, null, true));
        assertEquals("暂无数据", TodayStatusPolicy.statusTitle(false, false, false, null, false));
        assertEquals("风控限停中", TodayStatusPolicy.statusTitle(true, true, true, null, false));
        assertEquals("宿主离线", TodayStatusPolicy.statusTitle(true, false, false, null, false));
        assertEquals("正常", TodayStatusPolicy.statusTitle(true, false, true, null, false));
    }

    @Test
    public void statusSummaryBranches() {
        assertEquals("模块版本未知·timeout", TodayStatusPolicy.statusSummary(false, "", "", "timeout", false));
        assertEquals("模块版本读取中…", TodayStatusPolicy.statusSummary(false, null, "", null, true));
        assertEquals("模块版本未知·请确认宿主已配对", TodayStatusPolicy.statusSummary(false, null, "", null, false));
        assertEquals("模块版本v1.2·清除或刷新失败：io",
                TodayStatusPolicy.statusSummary(true, "1.2", "12:00", "io", false));
        assertEquals("模块版本v未知", TodayStatusPolicy.statusSummary(true, "  ", "", null, false));
        assertEquals("模块版本v1.2·更新于 12:00",
                TodayStatusPolicy.statusSummary(true, "1.2", "12:00", null, false));
    }

    @Test
    public void emptyHintBranches() {
        assertEquals("取不到数据，无法判断", TodayStatusPolicy.emptyHint(false, true, "timeout", false));
        assertEquals("刷新失败，以下是上次数据", TodayStatusPolicy.emptyHint(true, true, "io", false));
        assertEquals("读取中…", TodayStatusPolicy.emptyHint(true, true, null, true));
        assertEquals("宿主离线，任务未执行", TodayStatusPolicy.emptyHint(true, false, null, false));
        assertEquals("本次启动以来还没有模块跑过，或宿主刚重启",
                TodayStatusPolicy.emptyHint(true, true, null, false));
    }

    @Test
    public void retryOnlyWhenFirstLoadFailedAndIdle() {
        assertTrue(TodayStatusPolicy.shouldShowRetry(false, "timeout", false, false));
        assertFalse(TodayStatusPolicy.shouldShowRetry(false, null, false, false));
        assertFalse(TodayStatusPolicy.shouldShowRetry(false, "timeout", true, false));
        assertFalse(TodayStatusPolicy.shouldShowRetry(false, "timeout", false, true));
        assertFalse(TodayStatusPolicy.shouldShowRetry(true, "io", false, false));
        assertEquals("重试", TodayStatusPolicy.retryText());
    }

    @Test
    public void refreshDescription() {
        assertEquals("清除接口冷却并刷新", TodayStatusPolicy.refreshDescription(false));
        assertEquals("清除接口冷却并刷新中", TodayStatusPolicy.refreshDescription(true));
    }
}
