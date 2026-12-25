package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 主题「恢复默认设置」策略：
 * - 重置前先确认，避免误触把整份主题设置清空；
 * - 仅当重置的是当前启用主题时才需要 applyActive；
 * - 启用主题选择「仅替换首页」时，内置经典主题的设置会被拿来应用底栏/玻璃绑定，
 *   重置经典主题也必须重新套用绑定（原实现只处理 activeTheme，漏了这一支）。
 */
public final class ThemeResetPolicy {

    private ThemeResetPolicy() {
    }

    /** 重置的是当前启用主题：走 applyActive 重新计算生效值 */
    public static boolean shouldApplyActive(String activePrefId, String targetPrefId) {
        return activePrefId != null && activePrefId.equals(targetPrefId);
    }

    /**
     * 非当前主题，但正在以「仅替换首页」方式为主界面提供底栏/取色/玻璃绑定：
     * 重置后只需重新套用绑定，不能调用 applyActive（否则会把 activeTheme 改掉）。
     */
    public static boolean shouldReapplyBindings(
            String activePrefId,
            String targetPrefId,
            boolean replaceHomeOnly,
            String classicPrefId
    ) {
        if (shouldApplyActive(activePrefId, targetPrefId)) return false;
        return replaceHomeOnly && targetPrefId != null && targetPrefId.equals(classicPrefId);
    }

    public static String confirmTitle() {
        return "恢复默认设置";
    }

    public static String confirmText(String themeName) {
        String name = themeName == null || themeName.isEmpty() ? "该主题" : themeName;
        return "将「" + name + "」的 UI 比例、字体大小与设置项恢复为主题默认值？此操作不可撤销。";
    }

    public static String confirmLabel() {
        return "恢复默认";
    }

    public static String doneText(String themeName) {
        String name = themeName == null || themeName.isEmpty() ? "该主题" : themeName;
        return "已恢复「" + name + "」的默认设置";
    }
}
