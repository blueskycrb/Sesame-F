package io.github.daqinshihuang.sesame.model.task.antMember;

/**
 * 会员任务列表连续命中 1009 时的冷却阶梯。
 *
 * <p>1009 是临时风控，不是「今日已失效」。命中后应先休息再试，而不是写当日失败标记；
 * 冷却按当日连续命中次数升级，取到列表成功后由调用方清零。截止时间也存于当日整型标记，
 * 跨天随 Status 的每日重置一起清空。
 *
 * <p>纯逻辑类，无 Android / Xposed 依赖。
 */
public final class MemberRiskCooldown {

    /** 连续第 1 / 2 / 3 次及以后命中后的冷却：1 / 2 / 6 小时。 */
    private static final int[] COOLDOWN_SECONDS = {60 * 60, 2 * 60 * 60, 6 * 60 * 60};

    private MemberRiskCooldown() {
    }

    /** 记录一次连续命中；负数按首次处理，极大值不溢出。 */
    public static int nextHits(int currentHits) {
        int normalized = Math.max(currentHits, 0);
        return normalized == Integer.MAX_VALUE ? Integer.MAX_VALUE : normalized + 1;
    }

    /** 本次命中后的冷却秒数；命中次数小于 1 时按首次处理。 */
    public static int cooldownSeconds(int consecutiveHits) {
        int index = Math.min(Math.max(consecutiveHits, 1), COOLDOWN_SECONDS.length) - 1;
        return COOLDOWN_SECONDS[index];
    }

    /** 冷却截止时间（epoch 秒），用于与当前时间比较。 */
    public static long deadlineSeconds(long nowSeconds, int consecutiveHits) {
        return nowSeconds + cooldownSeconds(consecutiveHits);
    }

    /** 当前是否仍在冷却；截止时刻本身视为已到期。 */
    public static boolean isCoolingDown(long nowSeconds, long deadlineSeconds) {
        return deadlineSeconds > 0L && nowSeconds < deadlineSeconds;
    }

    /** 日志里的冷却时长文案，例如「1小时」「2小时」。 */
    public static String describeSeconds(int seconds) {
        if (seconds > 0 && seconds % 3600 == 0) {
            return (seconds / 3600) + "小时";
        }
        if (seconds > 0 && seconds % 60 == 0) {
            return (seconds / 60) + "分钟";
        }
        return Math.max(seconds, 0) + "秒";
    }
}
