package io.github.daqinshihuang.sesame.ui.settings;

/**
 * Doze 白名单（电源白名单）双通道的纯逻辑：root 通道的命令与提示文案。
 *
 * <p>系统「忽略电池优化」列表就是 deviceidle 白名单：有 root 时一条
 * {@code dumpsys deviceidle whitelist +包名} 就能静默加白，不必弹系统授权页；
 * 没有 root 才退回 {@code ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS}。
 * 真正的进程操作在 {@code util/DozeWhitelist} 里，本类只做可单测的拼接与文案。
 */
public final class DozeWhitelistPolicy {

    private DozeWhitelistPolicy() {
    }

    /** root 通道：把包名加入 deviceidle 白名单（等价于「忽略电池优化」已允许）。 */
    public static String addCommand(String packageName) {
        return "dumpsys deviceidle whitelist +" + packageName;
    }

    /** 已在白名单时的提示：不必再弹系统页。 */
    public static String alreadyText() {
        return "已在 Doze 白名单中";
    }

    /** root 通道成功。 */
    public static String rootSuccessText() {
        return "已通过 root 加入 Doze 白名单";
    }

    /** root 不可用，已转系统授权页。 */
    public static String fallbackText() {
        return "未获得 root，请在弹出的系统页里允许后台运行";
    }
}
