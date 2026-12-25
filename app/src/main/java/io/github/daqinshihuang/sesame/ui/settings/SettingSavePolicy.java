package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 设置页保存结果的统一语义。
 *
 * <p>基线里 {@code save()} 不返回结果，{@code saveAndFinish()} 调完就无条件 {@code finish()}：
 * 磁盘写满、存储权限被回收、保存动作正被导入占用时，用户看到一条 Toast 后页面照样关闭，改动直接丢失。
 * 这里把「无改动 / 已保存 / 失败 / 被占用」四种结果显式化，页面只按结果决定是否退出、是否通知宿主。
 */
public final class SettingSavePolicy {

    public enum Result {
        /** 内存没有改动，无需写盘 */
        NO_CHANGES,
        /** 本次写盘成功 */
        SAVED,
        /** 写盘失败（磁盘/权限/序列化异常），应留在页面允许重试 */
        FAILED,
        /** 另一个动作正占用互斥门（导入/导出/删除/切换），本次未保存 */
        BUSY
    }

    private SettingSavePolicy() {
    }

    /** 只有「无改动」或「已保存」才允许关闭页面。 */
    public static boolean canLeave(Result result) {
        return result == Result.NO_CHANGES || result == Result.SAVED;
    }

    /** 页面 onPause 时的静默保存条件：未在退出流程中且确实有改动。 */
    public static boolean quietSaveAllowed(boolean finishing, boolean hasChanges) {
        return !finishing && hasChanges;
    }

    /** 写盘成功才需要通知宿主重载。 */
    public static boolean shouldNotifyHost(Result result) {
        return result == Result.SAVED;
    }

    /** 保存成功后是否必须提示（用于三级页「全局配置已保存」等额外提示的判断）。 */
    public static boolean isSaved(Result result) {
        return result == Result.SAVED;
    }

    public static String successText() {
        return "保存成功！";
    }

    public static String failureText() {
        return "保存失败，改动未落盘";
    }

    public static String busyText() {
        return "正在处理，请稍候";
    }
}
