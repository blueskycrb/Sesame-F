package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.junit.Test;

public class FriendCleanupPolicyTest {

    @Test
    public void emptyHintPrioritizesLoadingThenFailureThenDiagnosticThenEmpty() {
        assertEquals("加载中…", FriendCleanupPolicy.emptyHint(true, false, "诊断"));
        assertEquals("加载中…", FriendCleanupPolicy.emptyHint(true, true, "诊断"));
        assertEquals(FriendCleanupPolicy.loadFailedText(), FriendCleanupPolicy.emptyHint(false, true, "诊断"));
        assertEquals("诊断", FriendCleanupPolicy.emptyHint(false, false, "诊断"));
        assertEquals("暂无待删除好友", FriendCleanupPolicy.emptyHint(false, false, ""));
        assertEquals("暂无待删除好友", FriendCleanupPolicy.emptyHint(false, false, null));
    }

    @Test
    public void textsMatchBaselineWording() {
        assertEquals("待删除好友", FriendCleanupPolicy.title());
        assertEquals("加入白名单", FriendCleanupPolicy.addWhiteListText());
        assertEquals("转至好友统计", FriendCleanupPolicy.gotoStatsText());
        assertEquals("取消", FriendCleanupPolicy.cancelText());
        assertEquals("已加入白名单并从待删除名单移除", FriendCleanupPolicy.whiteListDoneText());
        assertEquals("加入白名单失败", FriendCleanupPolicy.whiteListFailedText());
        assertEquals("名单移除失败，请检查存储空间", FriendCleanupPolicy.pendingRemoveFailedText());
        assertEquals("名单读取失败，请重新进入页面", FriendCleanupPolicy.reloadFailedText());
        assertEquals("待删除名单读取失败，请检查文件是否损坏", FriendCleanupPolicy.loadFailedText());
    }

    @Test
    public void previewTimeTextMatchesBaselineFormat() {
        String text = FriendCleanupPolicy.previewTimeText(0L, Locale.CHINA);
        assertTrue(text, text.matches("^预演时间: \\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}$"));
    }
}
