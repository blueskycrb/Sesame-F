package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 深浅色偏好单一写入路径策略。
 * <p>原实现同时写 AppConfig（共享目录 appConfig.json）与 UI 进程私有 sesame_f_ui_state，
 * 两份都可能独立成功/失败，形成双真源。改为：AppConfig.save() 成功时清除私有副本，
 * 只有保存失败（如独立界面进程写不了共享目录）才退化为写私有副本作为兜底；
 * 读取时私有副本存在则优先（说明上次写共享目录失败，内存值与文件可能不一致）。
 */
public final class UiModePolicy {

    private UiModePolicy() {
    }

    public static boolean readFollowSystem(boolean hasLegacy, boolean legacyValue, Boolean appConfigValue) {
        if (hasLegacy) return legacyValue;
        return appConfigValue != null ? appConfigValue : true;
    }

    public static boolean readDarkMode(boolean hasLegacy, boolean legacyValue, Boolean appConfigValue) {
        if (hasLegacy) return legacyValue;
        return appConfigValue != null ? appConfigValue : false;
    }

    /** 共享目录写失败才写 UI 私有副本 */
    public static boolean shouldWriteLegacy(boolean appConfigSaved) {
        return !appConfigSaved;
    }

    /** 共享目录写成功就清掉私有副本，避免下次读到旧值 */
    public static boolean shouldClearLegacy(boolean appConfigSaved) {
        return appConfigSaved;
    }
}
