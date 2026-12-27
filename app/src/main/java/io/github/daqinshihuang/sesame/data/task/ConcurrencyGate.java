package io.github.daqinshihuang.sesame.data.task;

import java.util.concurrent.atomic.AtomicInteger;

import io.github.daqinshihuang.sesame.data.AccountSwitchConfig;
import io.github.daqinshihuang.sesame.util.RunGeneration;

/**
 * 可动态调整的模型并发闸门。
 *
 * <p>为什么不用 {@link java.util.concurrent.Semaphore}：许可数创建后无法修改，
 * 而线程数需要做到「改完立刻生效」。这里用「上限 + 已占用」两个计数实现，
 * 调小上限时正在跑的任务不受影响，只会拦住后来的任务；调大则立即多放行。
 *
 * <p>线程数与执行强度正交：强度只管间隔/重试/预算/熔断，本类只管同时跑几个模型。
 */
public final class ConcurrencyGate {

    public static final int MIN = 2;
    public static final int MAX = 8;
    /** 默认值：与 3.9.x 以来的固定并发一致，保证不改配置时行为不变。 */
    public static final int DEFAULT = 2;

    private static final long CONFIG_REFRESH_MS = 1000L;

    private static final AtomicInteger limit = new AtomicInteger(DEFAULT);
    private static final AtomicInteger inUse = new AtomicInteger(0);
    private static volatile long lastRefreshAt;

    private ConcurrencyGate() {
    }

    public static int limit() {
        return limit.get();
    }

    public static int inUse() {
        return inUse.get();
    }

    public static int clamp(int value) {
        return Math.max(MIN, Math.min(MAX, value));
    }

    /**
     * 从公共配置同步线程数，最多每秒读一次，避免每个槽位都读文件。
     * 配置损坏或读取失败时保留当前上限，不擅自放大并发。
     */
    public static void refreshFromConfig() {
        long now = System.currentTimeMillis();
        if (now - lastRefreshAt < CONFIG_REFRESH_MS) {
            return;
        }
        lastRefreshAt = now;
        try {
            applyConfigured(AccountSwitchConfig.read().getThreadConcurrency());
        } catch (Throwable ignored) {
            // 读不到配置就维持现状
        }
    }

    /** 纯映射，便于单测：越界值夹到 2-8。 */
    public static int applyConfigured(int value) {
        int clamped = clamp(value);
        limit.set(clamped);
        return clamped;
    }

    /** 显式设定上限（配置页保存后立即调用，无需等下一次刷新）。 */
    public static void setLimit(int value) {
        limit.set(clamp(value));
    }

    /**
     * 获取一个并发槽位。
     *
     * @param timeoutMs 最长等待时间；<=0 表示立即返回
     * @return true=已占位，调用方必须在收尾时 {@link #release()}
     */
    public static boolean tryAcquire(long timeoutMs) throws InterruptedException {
        long deadline = System.currentTimeMillis() + Math.max(0L, timeoutMs);
        while (true) {
            if (RunGeneration.isStale()) {
                return false;
            }
            int current = inUse.get();
            if (current < limit.get() && inUse.compareAndSet(current, current + 1)) {
                return true;
            }
            if (System.currentTimeMillis() >= deadline) {
                return false;
            }
            Thread.sleep(20L);
        }
    }

    public static void release() {
        inUse.updateAndGet(value -> value > 0 ? value - 1 : 0);
    }

    /** 复位：进程内所有任务停止时调用，避免残留计数把闸门永久占死。 */
    public static void reset() {
        inUse.set(0);
    }
}
