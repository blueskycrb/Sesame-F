package io.github.daqinshihuang.sesame.ui.settings;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 好友清理「待删除好友」页面的文案与状态展示策略。
 *
 * <p>基线把加载中 / 空名单 / 读取失败混为一谈（名单文件损坏时依然提示「暂无待删除好友」），
 * 且菜单项、结果 Toast 与预演时间格式都硬编码在 Composable 中。这里统一收口，
 * 文案与基线保持一致，仅新增区分「读取失败」的提示。
 */
public final class FriendCleanupPolicy {

    private FriendCleanupPolicy() {
    }

    public static String title() {
        return "待删除好友";
    }

    public static String loadingText() {
        return "加载中…";
    }

    public static String emptyText() {
        return "暂无待删除好友";
    }

    public static String loadFailedText() {
        return "待删除名单读取失败，请检查文件是否损坏";
    }

    public static String addWhiteListText() {
        return "加入白名单";
    }

    public static String gotoStatsText() {
        return "转至好友统计";
    }

    public static String cancelText() {
        return "取消";
    }

    public static String whiteListDoneText() {
        return "已加入白名单并从待删除名单移除";
    }

    public static String whiteListFailedText() {
        return "加入白名单失败";
    }

    public static String pendingRemoveFailedText() {
        return "名单移除失败，请检查存储空间";
    }

    public static String reloadFailedText() {
        return "名单读取失败，请重新进入页面";
    }

    /** 空态展示：优先加载中，其次读取失败，再次诊断原因，最后空名单。 */
    public static String emptyHint(boolean loading, boolean failed, String diagnostic) {
        if (loading) return loadingText();
        if (failed) return loadFailedText();
        return diagnostic != null && !diagnostic.isEmpty() ? diagnostic : emptyText();
    }

    /** 预演时间格式（与基线一致）。 */
    public static String previewTimeText(long time, Locale locale) {
        return "预演时间: " + new SimpleDateFormat("yyyy-MM-dd HH:mm", locale).format(new Date(time));
    }
}
