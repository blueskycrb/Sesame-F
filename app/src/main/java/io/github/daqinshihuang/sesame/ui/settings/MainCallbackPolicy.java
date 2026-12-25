package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 主界面异步回调的存活守卫策略。
 *
 * <p>主界面 onCreate / onResume 会注册 {@code ViewAppInfo.setRunTypeListener}、触发
 * {@code AppUpdateManager.checkOnLaunch} / {@code maybeCheckOnResume} 与
 * {@code GitHubApkVerifier.verifyAsync}，并在 {@code probeRunType()} 中启动
 * {@code run-type-probe} 线程。这些回调或延迟任务（{@code titleRunner}）在页面销毁后
 * 仍可能被投递到主线程，若直接改写 Compose 状态或更新副标题，就会对已销毁页面产生副作用。
 *
 * <p>约定：所有回主线程的入口先用 {@link #shouldDeliverUi} 判定存活；带代际的探测任务
 * 再用 {@link #shouldDeliverProbe} 同时判定代际与存活。后台工具线程（如 APK 校验、
 * 宿主配置推送）必须自行兜底异常，避免未捕获异常终止线程或把回调异常抛给调用方。
 */
public final class MainCallbackPolicy {

    private MainCallbackPolicy() {
    }

    /** 页面仍存活、未处于结束流程且未销毁时，才允许投递 UI 回调。 */
    public static boolean shouldDeliverUi(boolean alive, boolean finishing, boolean destroyed) {
        return UiTaskGuardPolicy.shouldDeliverUi(alive, finishing, destroyed);
    }

    /** 探测代际未过期且页面仍存活时，才允许应用探测结果。 */
    public static boolean shouldDeliverProbe(int generation, int currentGeneration,
                                             boolean alive, boolean finishing, boolean destroyed) {
        return generation == currentGeneration && shouldDeliverUi(alive, finishing, destroyed);
    }
}
