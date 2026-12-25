package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 返回 / 退出动作的前置决策。
 *
 * <p>基线里导入、导出、配置推送进行中仍然可以直接返回退出：页面关掉后回调还在已销毁的 Activity 上弹提示，
 * 再次进入又只看到「正在处理，请稍候」而不知道原因。退出前先问一次这里，忙时明确告知并留在页面。
 */
public final class SettingExitPolicy {

    public enum Action {
        /** 无改动，直接退出 */
        LEAVE,
        /** 有改动，保存成功后再退出 */
        SAVE_THEN_LEAVE,
        /** 有动作占用互斥门，本次不允许退出 */
        BLOCK_BUSY
    }

    private SettingExitPolicy() {
    }

    public static Action decide(boolean hasChanges, boolean busy) {
        if (busy) return Action.BLOCK_BUSY;
        return hasChanges ? Action.SAVE_THEN_LEAVE : Action.LEAVE;
    }

    public static boolean blocked(boolean busy) {
        return busy;
    }

    public static String busyMessage() {
        return "正在导入或导出，请稍候再退出";
    }
}
