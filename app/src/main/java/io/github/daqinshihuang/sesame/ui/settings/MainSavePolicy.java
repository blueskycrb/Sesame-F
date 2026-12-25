package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 主界面设置保存结果提示策略。
 * <p>基线主界面有近 30 处 {@code AppConfig.save()} 直接丢弃返回值：
 * 共享目录不可写（权限被回收、存储异常）时开关看起来切换了、界面上也变了，
 * 实际没有落盘，下次启动又回到旧值，用户完全无感知。
 */
public final class MainSavePolicy {

    private MainSavePolicy() {
    }

    public static boolean isSaved(boolean result) {
        return result;
    }

    public static String failureToast() {
        return "保存失败，请检查存储权限";
    }

    public static String failureToast(String item) {
        if (item == null || item.trim().isEmpty()) return failureToast();
        return "「" + item.trim() + "」保存失败，请检查存储权限";
    }
}
