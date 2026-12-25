package io.github.daqinshihuang.sesame.util.log;

/**
 * 日志分段策略：把「何时探测文件、是否切段、切段起点」从 {@code CustomDateFileNameGenerator}
 * 里抽成纯函数。
 *
 * <p>基线 {@code generateFileName} 每写一条日志都会执行
 * {@code new File(LOG_DIRECTORY_FILE, currentName).exists()}，即每条日志一次 {@code stat}；
 * 分段大小检查本来已有 2 秒节流，存在性检查却没有。这里把存在性检查与大小检查合并为
 * 同一个 {@link #CHECK_INTERVAL_MS} 节流窗口：每条日志只做整数比较，最多每 2 秒做一次文件探测。
 *
 * <p>纯逻辑、无 Android 依赖。
 */
public final class LogSegmentPolicy {

    /** 单段最长保留时长：24 小时，正常情况下一天最多一个文件。 */
    public static final long SEGMENT_ROLL_MS = 24L * 60 * 60 * 1000;
    /** 单段大小上限：4 MB，写满后才切段。 */
    public static final long SEGMENT_MAX_BYTES = 4L * 1024 * 1024;
    /** 只在最近一天内的文件上续写，避免把很久以前的名字重新唤醒。 */
    public static final long ADOPT_MAX_AGE_MS = 24L * 60 * 60 * 1000;
    /** 文件探测（存在性 + 大小）最短间隔：2 秒一次足够。 */
    public static final long CHECK_INTERVAL_MS = 2000L;

    private LogSegmentPolicy() {
    }

    /**
     * 是否到了探测当前分段（存在性 / 大小）的时间。
     *
     * @param now         当前时间戳
     * @param lastProbeAt 上次探测时间（0 或负数表示从未探测）
     */
    public static boolean probeDue(long now, long lastProbeAt) {
        if (lastProbeAt <= 0L) {
            return true;
        }
        if (now < lastProbeAt) {
            // 时钟回拨：按到期处理，避免长期不再探测
            return true;
        }
        return now - lastProbeAt >= CHECK_INTERVAL_MS;
    }

    /** 当前分段是否已满（达到 4MB 上限）。 */
    public static boolean sizeRoll(long fileSize) {
        return fileSize >= SEGMENT_MAX_BYTES;
    }

    /** 当前分段是否已超过 24 小时寿命。 */
    public static boolean timeRoll(long segmentStart, long now) {
        return now - segmentStart >= SEGMENT_ROLL_MS;
    }

    /**
     * 切段后的新段起点：沿用已有分段时保证严格递增（同一毫秒连续切段 +1ms），
     * 首次建档直接用当前时间。
     */
    public static long rollStart(boolean hasCurrentName, long segmentStart, long now) {
        if (!hasCurrentName) {
            return now;
        }
        return Math.max(now, segmentStart + 1L);
    }

    /**
     * 续写（adopt）目录里已有分段的条件：文件未写满，且起点在最近 24 小时内。
     * <p>与基线 {@code adoptLatestSegment} 的判断一致：写满的不续写；超过 24 小时的不续写。
     */
    public static boolean canAdopt(long fileSize, long ageMs) {
        return fileSize < SEGMENT_MAX_BYTES && ageMs < ADOPT_MAX_AGE_MS;
    }
}
