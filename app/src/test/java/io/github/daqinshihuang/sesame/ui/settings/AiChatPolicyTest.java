package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class AiChatPolicyTest {

    @Test
    public void accountSummaryPrefersNameThenAccountThenUid() {
        assertEquals("小明：138****1234", AiChatPolicy.accountSummary("小明", "138****1234", "u1"));
        assertEquals("小明：u1", AiChatPolicy.accountSummary("小明", null, "u1"));
        assertEquals("138****1234", AiChatPolicy.accountSummary("", "138****1234", "u1"));
        assertEquals("u1", AiChatPolicy.accountSummary(null, null, "u1"));
        assertEquals("小明：138", AiChatPolicy.accountSummary(" 小明 ", " 138 ", "u1"));
        assertEquals("u1", AiChatPolicy.accountSummary("   ", "   ", "u1"));
    }

    @Test
    public void resetSelectionOnlyWhenAccountMissing() {
        assertFalse(AiChatPolicy.shouldResetSelection(Arrays.asList("", "u1"), "u1"));
        assertFalse(AiChatPolicy.shouldResetSelection(Arrays.asList("", "u1"), ""));
        assertTrue(AiChatPolicy.shouldResetSelection(Arrays.asList("", "u1"), "u2"));
        assertFalse(AiChatPolicy.shouldResetSelection(Arrays.asList("", "u1"), null));
        assertFalse(AiChatPolicy.shouldResetSelection(Collections.singletonList(""), null));
        assertTrue(AiChatPolicy.shouldResetSelection(Collections.singletonList("u1"), null));
        assertTrue(AiChatPolicy.shouldResetSelection(null, ""));
    }

    @Test
    public void staleGenerationDetected() {
        assertFalse(AiChatPolicy.isStale(3, 3));
        assertTrue(AiChatPolicy.isStale(2, 3));
        assertTrue(AiChatPolicy.isStale(4, 3));
    }

    @Test
    public void switchMessageFallsBackToDefaultName() {
        assertEquals("已选择账号1，后续问答、指令与配置均使用该配置。", AiChatPolicy.switchMessage("账号1"));
        assertEquals("已选择默认配置，后续问答、指令与配置均使用该配置。", AiChatPolicy.switchMessage(""));
        assertEquals("已选择默认配置，后续问答、指令与配置均使用该配置。", AiChatPolicy.switchMessage(null));
    }

    @Test
    public void toastsAndTitlesStable() {
        assertEquals("请等待当前请求完成", AiChatPolicy.busyToast());
        assertEquals("账号配置加载失败", AiChatPolicy.loadFailedToast());
        assertEquals("请输入内容", AiChatPolicy.emptyInputToast());
        assertEquals("默认", AiChatPolicy.DEFAULT_TITLE);
        assertEquals("默认配置", AiChatPolicy.DEFAULT_CONFIG_NAME);
        assertEquals("使用默认配置，不对应具体账号", AiChatPolicy.DEFAULT_SUMMARY);
        assertTrue(AiChatPolicy.WELCOME_TEXT.contains("AI 助手"));
    }
}
