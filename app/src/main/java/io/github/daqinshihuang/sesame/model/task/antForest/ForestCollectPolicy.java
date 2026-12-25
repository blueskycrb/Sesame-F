package io.github.daqinshihuang.sesame.model.task.antForest;

/**
 * 森林收能量的纯判定策略：入口门禁、服务端时间、气泡状态与补收轮次。
 * <p>把这些边界从流程代码里抽出来，一是各入口（自己/好友/PK/批量）判定同源，
 * 二是可以脱离 Android 依赖做边界测试。
 */
public final class ForestCollectPolicy {

    /** 单次收取回包要求继续补收（canBeRobbedAgain）时最多连续补收的轮数 */
    public static final int MAX_ROB_ROUNDS = 4;
    /** 批量收取时单批气泡数上限（与 ForestCollectThrottle 的 L0 档位一致） */
    public static final int MAX_BATCH_SIZE = 6;

    private static final String[] KNOWN_STATUS = {"AVAILABLE", "WAITING", "INSUFFICIENT", "ROBBED"};

    private ForestCollectPolicy() {
    }

    /**
     * 收能量入口统一门禁：模块已判错、账号被风控限制、或当日已确认被处罚时都不再发起收取。
     */
    public static boolean shouldSkipCollect(boolean hasErrorWait, boolean restricted, boolean punishedToday) {
        return hasErrorWait || restricted || punishedToday;
    }

    /** 服务端时间戳必须为正且不过于夸张（说明主页回包有效）。 */
    public static boolean isUsableServerTime(long serverTime) {
        return serverTime > 0;
    }

    /** 气泡状态是否在已知枚举内，避免 valueOf 对未知值抛异常打断整页收取。 */
    public static boolean isKnownCollectStatus(String raw) {
        String status = raw == null ? "" : raw.trim().toUpperCase();
        for (String item : KNOWN_STATUS) {
            if (item.equals(status)) {
                return true;
            }
        }
        return false;
    }

    /** 批量气泡数钳位到 [1, MAX_BATCH_SIZE]。 */
    public static int clampBatchSize(int requested) {
        if (requested < 1) {
            return 1;
        }
        return Math.min(requested, MAX_BATCH_SIZE);
    }

    /**
     * 是否还能继续补收：collectCount 由 {@code setNeedDouble()} 每发起一轮自增，
     * 初始 0。达到 {@link #MAX_ROB_ROUNDS} 后不再递归，防止服务端异常回包造成无限请求。
     */
    public static boolean canRobAgain(Integer collectCount) {
        return (collectCount == null ? 0 : collectCount) < MAX_ROB_ROUNDS;
    }
}
