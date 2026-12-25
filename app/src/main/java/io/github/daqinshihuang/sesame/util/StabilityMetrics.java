package io.github.daqinshihuang.sesame.util;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 稳定性指标计数（STEP 8.12）。
 *
 * <p>把「闪退反馈」变成可量化指标：启动次数、崩溃次数、ANR、低内存告警，
 * 按紧凑指纹（模块版本 / 支付宝版本 / 框架 / ROM）分组落盘，
 * 供版本回归对照与「到底修没修好」的验收。
 *
 * <p>纯内存计数 + 按天追加一行 JSON 风格汇总，不联网、不上传、不含明文凭据。
 */
public final class StabilityMetrics {

    private static final ConcurrentHashMap<String, Bucket> BUCKETS = new ConcurrentHashMap<>();
    private static final AtomicInteger BOOT_COUNT = new AtomicInteger();
    private static final AtomicInteger CRASH_COUNT = new AtomicInteger();
    private static final AtomicInteger ANR_COUNT = new AtomicInteger();
    private static final AtomicInteger LOW_MEMORY_COUNT = new AtomicInteger();

    private StabilityMetrics() {
    }

    public static void onBoot() {
        BOOT_COUNT.incrementAndGet();
        flushSnapshot();
    }

    public static void onCrash(String fingerprint) {
        CRASH_COUNT.incrementAndGet();
        bucketOf(fingerprint).crashes.incrementAndGet();
        flushSnapshot();
    }

    public static void onAnr(String fingerprint) {
        ANR_COUNT.incrementAndGet();
        bucketOf(fingerprint).anrs.incrementAndGet();
        flushSnapshot();
    }

    public static void onLowMemory(int level) {
        LOW_MEMORY_COUNT.incrementAndGet();
        if (level >= 15) { // TRIM_MEMORY_RUNNING_CRITICAL / COMPLETE
            flushSnapshot();
        }
    }

    public static int bootCount() {
        return BOOT_COUNT.get();
    }

    public static int crashCount() {
        return CRASH_COUNT.get();
    }

    public static int anrCount() {
        return ANR_COUNT.get();
    }

    public static int lowMemoryCount() {
        return LOW_MEMORY_COUNT.get();
    }

    /** 当前进程崩溃率（0~1），启动次数为 0 时返回 0。纯函数，便于单元测试。 */
    public static double crashRate(int boots, int crashes) {
        return boots <= 0 ? 0d : (double) crashes / boots;
    }

    public static double currentCrashRate() {
        return crashRate(BOOT_COUNT.get(), CRASH_COUNT.get());
    }

    /** 输出一行可读快照，供日志检索与人工比对。 */
    public static String snapshot() {
        return "boot=" + BOOT_COUNT.get()
                + " crash=" + CRASH_COUNT.get()
                + " anr=" + ANR_COUNT.get()
                + " lowMem=" + LOW_MEMORY_COUNT.get()
                + " crashRate=" + String.format(Locale.US, "%.2f%%", currentCrashRate() * 100)
                + " fp=" + CrashFingerprint.compact();
    }

    private static void flushSnapshot() {
        try {
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
            DayFileAppender.append("metrics", time + " " + snapshot() + "\n");
        } catch (Throwable ignored) {
        }
    }

    private static Bucket bucketOf(String fingerprint) {
        String key = fingerprint == null ? "unknown" : fingerprint;
        Bucket b = BUCKETS.get(key);
        if (b == null) {
            Bucket created = new Bucket();
            Bucket prev = BUCKETS.putIfAbsent(key, created);
            b = prev == null ? created : prev;
        }
        return b;
    }

    /** 供诊断导出：按指纹分组的崩溃计数。 */
    public static String bucketSummary() {
        StringBuilder sb = new StringBuilder();
        for (java.util.Map.Entry<String, Bucket> e : BUCKETS.entrySet()) {
            sb.append(e.getKey()).append(" -> crash=").append(e.getValue().crashes.get())
                    .append(" anr=").append(e.getValue().anrs.get()).append('\n');
        }
        return sb.toString();
    }

    static void resetForTest() {
        BUCKETS.clear();
        BOOT_COUNT.set(0);
        CRASH_COUNT.set(0);
        ANR_COUNT.set(0);
        LOW_MEMORY_COUNT.set(0);
    }

    private static final class Bucket {
        final AtomicInteger crashes = new AtomicInteger();
        final AtomicInteger anrs = new AtomicInteger();
    }
}
