package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 隐藏/恢复桌面图标策略：切换前确认，切换后回读组件状态校验并给出结果提示。
 */
public final class IconVisibilityPolicy {

    private IconVisibilityPolicy() {
    }

    /** 目标状态与当前一致时不弹确认（例如界面状态过期） */
    public static boolean isValidTarget(boolean currentHidden, boolean targetHidden) {
        return currentHidden != targetHidden;
    }

    public static String confirmTitle(boolean hide) {
        return hide ? "隐藏桌面图标" : "恢复桌面图标";
    }

    public static String confirmText(boolean hide) {
        return hide
                ? "隐藏后桌面图标会消失，可随时在本页面恢复；确定隐藏？"
                : "确定恢复桌面图标？";
    }

    /** 回读组件启用状态，确认系统真的按目标状态生效 */
    public static boolean verify(boolean expectedHidden, boolean actualHidden) {
        return expectedHidden == actualHidden;
    }

    public static String resultText(boolean hidden) {
        return hidden ? "已隐藏桌面图标" : "已恢复桌面图标";
    }

    public static String failText() {
        return "图标状态修改失败，请检查系统是否限制";
    }
}
