package io.github.daqinshihuang.sesame.ui.settings;

/**
 * 宿主侧黑名单周期重置的判定与写盘结果文案策略。
 *
 * <p>{@code ApplicationHook.resetBlacklistsIfDue()} 在初始化与任务 tick 中作为漏闹钟补偿执行：
 * 排期缺失时补排到下一次 00:00，到点后清空全部黑名单并重排。两处都要把新排期写进
 * {@code AppConfig}，但基线直接丢弃 {@code AppConfig.save()} 的返回值，写盘失败时仍记录
 * 「下次黑名单重置时间」，掩盖了排期未持久化的问题。
 *
 * <p>约定：写盘成功才记录成功日志；写盘失败记录 {@link #saveFailedText()}，下一轮 tick
 * 会重新检查并重试，不会误以为排期已落盘。
 */
public final class BlacklistResetPolicy {

    private BlacklistResetPolicy() {
    }

    /** 是否到了需要重置黑名单的时刻（排期缺失或已过期）。 */
    public static boolean shouldReset(long nextAt, long now) {
        return nextAt <= 0L || now >= nextAt;
    }

    /** 重置排期成功落盘后的记录文案。 */
    public static String recordSuccessText(String timeStr) {
        return "下次黑名单重置时间：" + timeStr;
    }

    /** 排期写盘失败时的记录文案：提示将在下一轮重试。 */
    public static String saveFailedText() {
        return "黑名单重置排期写入失败，将在下次检查时重试";
    }
}
