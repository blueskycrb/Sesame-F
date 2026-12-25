package io.github.daqinshihuang.sesame.ui.settings;

import java.util.concurrent.atomic.AtomicReference;

/**
 * 设置页所有会改动/覆盖配置的动作共用的一道门：同一时刻只允许一个动作在跑。
 *
 * <p>基线里导入、导出、删除、全局模式切换都可以被连点并发触发：两次导入会各自备份/覆盖配置并各起一条
 * 同步线程；导入进行中退出页面还可能触发保存，把旧内存覆盖到刚导入的文件上。这里用 CAS 互斥，
 * 拒绝时记一次指标。
 */
public final class SettingActionGate {

    public enum Action {
        IMPORT,
        EXPORT,
        DELETE,
        MODE_SWITCH,
        SAVE
    }

    private static final AtomicReference<Action> CURRENT = new AtomicReference<>(null);

    private SettingActionGate() {
    }

    /** 尝试占用门；已有动作在执行时返回 false（并计入 actionRejected）。 */
    public static boolean tryEnter(Action action) {
        if (action == null) return false;
        if (CURRENT.compareAndSet(null, action)) return true;
        SettingMetrics.onActionRejected();
        return false;
    }

    /** 释放门；只有当前占用者是自己时才释放，避免误清别人的动作。 */
    public static void exit(Action action) {
        if (action != null) CURRENT.compareAndSet(action, null);
    }

    /** 当前正在执行的动作，空闲时为 null。 */
    public static Action current() {
        return CURRENT.get();
    }

    public static boolean isBusy() {
        return CURRENT.get() != null;
    }

    /** 测试与异常恢复用：强制清空。 */
    public static void reset() {
        CURRENT.set(null);
    }
}
