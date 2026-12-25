package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 后台线程任务向页面投递 UI 回调的生命周期守卫策略。
 *
 * <p>设置页与分组字段页的存储/导出/导入任务运行在独立后台线程上，页面销毁（旋转、返回、
 * 系统回收）后这些线程仍可能继续执行。若不加守卫，已销毁页面仍会触发重组、Toast 甚至
 * 拉起 ActivityResultLauncher；而若简单丢弃回调，全局 {@code SettingActionGate} 又可能
 * 永久停留在占用状态，导致后续所有设置操作被「正在处理，请稍候」挡住。
 *
 * <p>约定：UI 回调入口先用 {@link #shouldDeliverUi} 判定；无论是否投递，
 * 全局动作门都必须在 {@code finally} 或早退分支中释放。
 */
public final class UiTaskGuardPolicy {

    private UiTaskGuardPolicy() {
    }

    /** 页面仍存活、未处于结束流程且未销毁时，才允许投递 UI 回调。 */
    public static boolean shouldDeliverUi(boolean alive, boolean finishing, boolean destroyed) {
        return alive && !finishing && !destroyed;
    }

    /** 导出失败提示（与既有文案保持一致）。 */
    public static String exportFailedText() {
        return "导出失败！";
    }

    /** 导入失败提示（与既有文案保持一致）。 */
    public static String importFailedText() {
        return "导入失败！";
    }

    /** 导入后重新加载配置失败提示（与既有文案保持一致）。 */
    public static String importReloadFailedText() {
        return "导入后加载配置失败";
    }
}
