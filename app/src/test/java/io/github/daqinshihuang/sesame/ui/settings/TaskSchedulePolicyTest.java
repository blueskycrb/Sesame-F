package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;

import org.junit.Test;

public class TaskSchedulePolicyTest {

    @Test
    public void ruleLineFormatsGroupAndTimes() {
        assertEquals("森林：08:00、19:00", TaskSchedulePolicy.ruleLine("森林", "08:00、19:00"));
        assertEquals("未知模块：08:00", TaskSchedulePolicy.ruleLine("", "08:00"));
        assertEquals("森林：", TaskSchedulePolicy.ruleLine("森林", null));
    }

    @Test
    public void deleteConfirmTextListsAccountGroupAndTimes() {
        String text = TaskSchedulePolicy.deleteConfirmText("昵称A", "森林", Arrays.asList("08:00", "19:00"));
        assertTrue(text.contains("账号：昵称A"));
        assertTrue(text.contains("模块：森林"));
        assertTrue(text.contains("时间：08:00、19:00"));
        assertEquals("删除定时任务", TaskSchedulePolicy.deleteConfirmTitle());
        assertEquals("删除", TaskSchedulePolicy.deleteConfirmLabel());
        assertEquals("取消", TaskSchedulePolicy.deleteCancelLabel());
    }

    @Test
    public void deleteConfirmTextToleratesEmptyTimes() {
        String text = TaskSchedulePolicy.deleteConfirmText(null, null, Collections.<String>emptyList());
        assertTrue(text.contains("账号：该账号"));
        assertTrue(text.contains("模块：该模块"));
        assertFalse(text.contains("时间："));
    }

    @Test
    public void deleteDoneToastNamesGroup() {
        assertEquals("已删除「森林」的定时任务", TaskSchedulePolicy.deleteDoneToast("森林"));
        assertEquals("已删除定时任务", TaskSchedulePolicy.deleteDoneToast(""));
        assertEquals("定时任务", TaskSchedulePolicy.SAVE_FAILED_ITEM);
    }

    @Test
    public void targetKeyAndRuleMatching() {
        assertEquals("u1|forest", TaskSchedulePolicy.targetKey("u1", "forest"));
        assertTrue(TaskSchedulePolicy.isSameAccount("u1", "u1"));
        assertFalse(TaskSchedulePolicy.isSameAccount("u1", "u2"));
        assertTrue(TaskSchedulePolicy.isSameAccount(null, null));
        assertTrue(TaskSchedulePolicy.isSameRule("u1", "forest", "u1", "forest"));
        assertFalse(TaskSchedulePolicy.isSameRule("u1", "forest", "u1", "farm"));
        assertFalse(TaskSchedulePolicy.isSameRule("u1", "forest", "u2", "forest"));
    }

    @Test
    public void focusOnlyOnNewCheck() {
        assertTrue(TaskSchedulePolicy.shouldRequestFocus(false, true));
        assertFalse(TaskSchedulePolicy.shouldRequestFocus(true, true));
        assertFalse(TaskSchedulePolicy.shouldRequestFocus(true, false));
        assertFalse(TaskSchedulePolicy.shouldRequestFocus(false, false));
    }
}
