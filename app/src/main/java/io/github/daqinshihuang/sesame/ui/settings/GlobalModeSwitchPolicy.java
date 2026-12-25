package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 「使用全局配置」开关的切换前置决策。
 *
 * <p>基线里切换会直接 ConfigV2.load() 重置内存，页面上未保存的编辑被吞掉且无提示；
 * AppConfig.setGlobalConfigMode 内部 save() 的返回值也被忽略，写盘失败时 UI 仍显示已切换。
 */
public final class GlobalModeSwitchPolicy {

    public enum Decision {
        /** 无未保存改动，直接切换 */
        SWITCH_NOW,
        /** 有未保存改动，先落盘成功再切换 */
        SAVE_FIRST,
        /** 互斥门被占用 */
        BLOCK_BUSY
    }

    private GlobalModeSwitchPolicy() {
    }

    public static Decision decide(boolean hasChanges, boolean busy) {
        if (busy) return Decision.BLOCK_BUSY;
        return hasChanges ? Decision.SAVE_FIRST : Decision.SWITCH_NOW;
    }

    public static String pendingSaveFailedText() {
        return "当前改动保存失败，未切换全局配置";
    }

    public static String switchFailedText() {
        return "保存全局配置失败，未切换";
    }

    public static String switchedText(boolean global) {
        return global ? "已切换为全局配置" : "已切换为账号配置";
    }
}
