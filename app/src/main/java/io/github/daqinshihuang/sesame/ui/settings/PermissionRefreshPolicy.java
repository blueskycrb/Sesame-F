package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 权限状态文案与刷新策略：
 * 主界面文件权限 / 后台优化的状态原本只在重组时计算一次，从系统设置页授权返回后
 * 设置页摘要仍是「未授权」。onResume 时递增刷新版本号，让摘要重新读取真实状态。
 */
public final class PermissionRefreshPolicy {

    private PermissionRefreshPolicy() {
    }

    public static String fileSummary(boolean granted) {
        return granted
                ? "已授权：可读写共享目录与配置备份"
                : "未授权：配置、日志与备份无法正常读写，点此申请";
    }

    public static String grantedToast() {
        return "文件权限已授权";
    }

    public static String requestFailedToast() {
        return "申请权限失败";
    }

    public static boolean shouldShowBatteryRequest(boolean batteryPermEnabled, boolean ignoringOptimizations) {
        return batteryPermEnabled && !ignoringOptimizations;
    }
}
