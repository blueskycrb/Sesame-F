package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 应用内更新检查策略：
 * - 检查在途时切换更新渠道：旧渠道的返回结果必须丢弃，不能覆盖新渠道状态；
 * - 切换渠道后旧的「忽略此版本」记录和自动检查节流都应失效；
 * - 关于页「上次检查」结果需落盘，进程重启后仍能看到；
 * - 关于页点「检查更新」应真正重新检查，而不是复用旧的 AVAILABLE 状态。
 */
public final class UpdateCheckPolicy {

    private UpdateCheckPolicy() {
    }

    /** 检查结果所属代际与当前代际不同 → 在途期间切过渠道，结果作废 */
    public static boolean isStale(long startedGeneration, long currentGeneration) {
        return startedGeneration != currentGeneration;
    }

    /** 切换渠道时旧版本的忽略记录不再适用，应清空 */
    public static boolean shouldResetIgnored(String oldChannel, String newChannel) {
        return oldChannel != null && !oldChannel.equals(newChannel);
    }

    /** 切换渠道时清空旧检查状态；下载中/校验中/待安装状态保留，避免打断用户 */
    public static boolean canClearStateOnChannelChange(String phaseName) {
        return !("DOWNLOADING".equals(phaseName)
                || "VERIFYING".equals(phaseName)
                || "READY".equals(phaseName)
                || "INSTALL_LAUNCHED".equals(phaseName));
    }

    /** 打开更新弹窗时是否沿用现有状态（不重新检查） */
    public static boolean shouldReuseStateOnOpen(String phaseName, boolean recheck) {
        if ("DOWNLOADING".equals(phaseName)
                || "VERIFYING".equals(phaseName)
                || "READY".equals(phaseName)
                || "INSTALL_LAUNCHED".equals(phaseName)
                || "ERROR_DOWNLOAD".equals(phaseName)) {
            return true;
        }
        return !recheck && "AVAILABLE".equals(phaseName);
    }

    /** 关于页「上次检查」摘要；无记录返回 null */
    public static String lastCheckText(long atMillis, String message) {
        if (atMillis <= 0L) return null;
        String time = new java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.getDefault())
                .format(new java.util.Date(atMillis));
        String msg = message == null ? "" : message;
        return time + " 检查：" + msg;
    }

    public static String checkingText() {
        return "正在检查更新…";
    }
}
