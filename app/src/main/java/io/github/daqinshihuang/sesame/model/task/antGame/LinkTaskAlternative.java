package io.github.daqinshihuang.sesame.model.task.antGame;

/**
 * 链接任务补做入口：保留原类名与 {@link GameTask} 兼容类型，实际实现统一委托 {@link TaskAlternative}。
 *
 * <p>原先本类复制了 {@code TaskAlternative} 全部实现，唯一行为差异是「爱心捐赠」
 * ({@code HEART_DONAT}) 允许通过链接 token 直接领奖。现通过
 * {@link TaskAlternative#handleGameTask(TaskAlternative.GameTask, boolean)} 的
 * {@code allowHeartDonat=true} 精确保留该差异，其余实现不再重复维护。
 */
public final class LinkTaskAlternative {

    private LinkTaskAlternative() {
    }

    /** 兼容既有调用方的嵌套类型；继承公共实现，链式 setter 全量复用。 */
    public static final class GameTask extends TaskAlternative.GameTask {
        public GameTask(String listTitle, String title, String desc, String targetUrl, String status) {
            super(listTitle, title, desc, targetUrl, status);
        }
    }

    public static boolean isTransactionTask(String bizKey) {
        return TaskAlternative.isTransactionTask(bizKey);
    }

    public static boolean isRealBehaviorTask(String title, String desc) {
        return TaskAlternative.isRealBehaviorTask(title, desc);
    }

    public static String firstNonEmpty(String... values) {
        return TaskAlternative.firstNonEmpty(values);
    }

    public static boolean handleGameTask(TaskAlternative.GameTask task) {
        return TaskAlternative.handleGameTask(task, true);
    }

    public static boolean takeExecuteQuota(String listTitle, String title, String desc) {
        return TaskAlternative.takeExecuteQuota(listTitle, title, desc);
    }

    public static boolean hasExecuteQuota(String listTitle, String title, String desc) {
        return TaskAlternative.hasExecuteQuota(listTitle, title, desc);
    }

    public static void recordExecuteQuota(String listTitle, String title, String desc) {
        TaskAlternative.recordExecuteQuota(listTitle, title, desc);
    }

    public static boolean completeByLink(TaskAlternative.GameTask task) {
        return TaskAlternative.completeByLink(task);
    }

    public static boolean completeThirdPartyJump(TaskAlternative.GameTask task) {
        return TaskAlternative.completeThirdPartyJump(task);
    }

    public static int rightsTimesToDo(int rightsTimes, int rightsTimesLimit) {
        return TaskAlternative.rightsTimesToDo(rightsTimes, rightsTimesLimit);
    }

    public static String rightsProgressText(int rightsTimes, int rightsTimesLimit, int doneIndex) {
        return TaskAlternative.rightsProgressText(rightsTimes, rightsTimesLimit, doneIndex);
    }
}
