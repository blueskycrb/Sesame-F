package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 云备份页「全量备份 / 全量恢复」与云端还原后的宿主推送反馈策略。
 *
 * <p>基线的全量备份、全量恢复（含解压写盘与宿主推送）都在主线程同步执行，
 * 且忽略 {@code HostBridge.pushConfigNow} 返回值，宿主未收到配置时仍提示「正在重载」。
 * 本类统一收口结果文案，页面只负责在后台线程判定并展示。
 */
public final class FullBackupPolicy {

    private FullBackupPolicy() {
    }

    /** 没有找到全量备份压缩包。 */
    public static String noBackupText() {
        return "没有找到备份文件";
    }

    /** 全量恢复解压写盘失败。 */
    public static String restoreFailedText() {
        return "恢复失败，请检查备份文件";
    }

    /** 全量恢复成功且宿主已收到推送。 */
    public static String restoreDoneText(int count) {
        return "已恢复 " + count + " 个配置文件，正在重载";
    }

    /** 全量恢复成功但宿主未响应推送。 */
    public static String restorePushFailedText(int count) {
        return "已恢复 " + count + " 个配置文件，但支付宝未响应；请确认支付宝正在运行后重新恢复";
    }

    /** 云端还原写盘成功但宿主推送失败（补发提示，不覆盖还原结果提示）。 */
    public static String remoteRestorePushFailedText() {
        return "配置已还原到本机，但支付宝未响应；请确认支付宝正在运行后重新推送";
    }

    /** 全量恢复结果文案：按恢复数量与宿主推送结果选择。 */
    public static String restoreOutcome(int restoredCount, boolean pushed) {
        if (restoredCount <= 0) {
            return restoreFailedText();
        }
        return pushed ? restoreDoneText(restoredCount) : restorePushFailedText(restoredCount);
    }
}
