package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 「外观」页全局开关与主题绑定项的同步策略。
 * <p>动态取色 / 悬浮底栏 / 液态玻璃档位与强度同时存在于主题设置里；
 * 原实现的外观页只改 LiquidGlass 全局状态，下一次 applyActive 会被主题自己的值覆盖回去。
 * 主题声明了该绑定 → 改动写回主题设置；主题用 fixedBindings 固定 → 不允许在此修改并给出提示。
 */
public final class AppearanceBindingPolicy {

    private AppearanceBindingPolicy() {
    }

    public static String booleanValue(boolean value) {
        return value ? "true" : "false";
    }

    /** GlassLevel 枚举名 → 主题设置取值 */
    public static String glassLevelValue(String enumName) {
        if ("STANDARD".equals(enumName)) return "standard";
        if ("ENHANCED".equals(enumName)) return "enhanced";
        return "off";
    }

    /** 主题设置取值 → 中文标签 */
    public static String glassLevelLabel(String value) {
        if ("standard".equals(value)) return "标准";
        if ("enhanced".equals(value)) return "增强";
        return "关闭";
    }

    /** GlassRefraction 枚举名 → 主题设置取值 */
    public static String refractionValue(String enumName) {
        if ("WEAK".equals(enumName)) return "weak";
        if ("STRONG".equals(enumName)) return "strong";
        return "medium";
    }

    /** 主题没有声明该绑定、却用 fixedBindings 固定了值 */
    public static boolean isLocked(boolean hasDefinition, boolean hasFixedValue) {
        return !hasDefinition && hasFixedValue;
    }

    public static String managedHint(String themeName) {
        String name = themeName == null || themeName.isEmpty() ? "当前主题" : themeName;
        return "由当前主题「" + name + "」管理，改动只写入该主题设置";
    }

    public static String lockedHint(String label) {
        String value = label == null || label.isEmpty() ? "固定值" : label;
        return "当前主题已固定为「" + value + "」，切换其它主题后才能修改";
    }
}
