package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 设置 →「系统 / 留存 / 外观 / 关于」四分组加强的纯 JVM 策略。
 *
 * <p>覆盖通知设置与后台权限跳转的包名校验、文件权限读取异常的保守兜底、
 * 留存滑块的钳制/去重写盘，以及各分组保存失败时的统一提示文案；
 * 全部为纯函数，便于 JUnit 直接回归。
 */
public final class SystemSettingsPolicy {

    /** 日志「显示条数」滑块合法范围，与 LogRetentionSettings 保持一致。 */
    public static final int MIN_LOG_ENTRIES = 50;
    public static final int MAX_LOG_ENTRIES = 10000;

    /** 配置缺省值：与 AppConfig 字段默认值保持一致，用于回滚。 */
    public static final int DEFAULT_LOG_KEEP_DAYS = 3;
    public static final int DEFAULT_LOG_MAX_ENTRIES = 500;
    public static final int DEFAULT_RESET_DAYS = 1;

    private SystemSettingsPolicy() {
    }

    /**
     * 系统设置页跳转的包名校验。
     * 只接受合法 Android 包名字符，拒绝空值、首尾点、连续点与超长输入，
     * 防止非法包名拼进 Intent 造成跳转失败或指向意外组件。
     */
    public static boolean isValidPackage(String pkg) {
        if (pkg == null) return false;
        int len = pkg.length();
        if (len < 3 || len > 128) return false;
        if (pkg.charAt(0) == '.' || pkg.charAt(len - 1) == '.') return false;
        if (pkg.contains("..")) return false;
        boolean hasDot = false;
        for (int i = 0; i < len; i++) {
            char c = pkg.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '.';
            if (!ok) return false;
            if (c == '.') hasDot = true;
        }
        return hasDot;
    }

    /**
     * 文件权限读取结果判定：读取异常时传 null，保守按未授权处理，
     * 避免把陈旧的 activity.hasPermission 当成当前已授权。
     */
    public static boolean filePermissionGranted(Boolean checked) {
        return checked != null && checked;
    }

    public static int clampKeepDays(int days) {
        return SettingsFunctionPolicy.clampDays(days);
    }

    public static int clampMaxEntries(int entries) {
        if (entries < MIN_LOG_ENTRIES) return MIN_LOG_ENTRIES;
        if (entries > MAX_LOG_ENTRIES) return MAX_LOG_ENTRIES;
        return entries;
    }

    /** 滑块提交时值未变化就不写盘、不广播，避免拖动结束反复 IO 与宿主重载。 */
    public static boolean shouldPersist(int previous, int value) {
        return previous != value;
    }

    // ── 系统分组文案 ────────────────────────────────────────────────────

    public static String notificationInvalidText() {
        return "通知设置目标应用无效，请重新进入设置页";
    }

    public static String notificationOpenFailedText() {
        return "未找到通知设置，请在系统应用设置中手动打开";
    }

    public static String batteryRequestFailedText() {
        return "申请后台权限失败，请在系统设置中手动为支付宝开启";
    }

    public static String uiModeSaveFailedText() {
        return "界面模式已临时生效，但共享配置保存失败，请检查存储权限";
    }

    // ── 关于分组文案 ────────────────────────────────────────────────────

    public static String updateChannelSwitchedText(String channelName) {
        String name = (channelName == null || channelName.trim().isEmpty()) ? "新渠道" : channelName.trim();
        return "已切换到" + name;
    }

    public static String clipboardUnavailableText(String groupNumber) {
        String no = (groupNumber == null || groupNumber.trim().isEmpty()) ? "" : groupNumber.trim();
        return "未能写入剪贴板，请手动搜索 QQ 群号 " + no;
    }
}
