package io.github.daqinshihuang.sesame.ui.settings;

/**
 * EMPTY 类型字段（「手动执行」类按钮）的交互策略。
 *
 * <p>旧 View 路径点击时会弹「确认执行该操作？」，`clickRunner == null` 时提示「无配置项」；
 * Compose 路径直接 {@code clickRunner?.run()}，确认弹窗被绕过、空操作也没有任何反馈。
 */
public final class FieldActionPolicy {

    private FieldActionPolicy() {
    }

    public static boolean hasAction(boolean hasRunner) {
        return hasRunner;
    }

    public static String confirmTitle() {
        return "警告";
    }

    public static String confirmText() {
        return "确认执行该操作？";
    }

    public static String noActionText() {
        return "无配置项";
    }
}
