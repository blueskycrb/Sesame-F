package io.github.daqinshihuang.sesame.model.task.antMember;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 首枪并发「有界线程池」（P2 稳定性）。
 *
 * <p>现有 {@code firstShotParallel} 每次都 {@code new Thread(...)} 起最多 5 条线程，且没有池化：
 * 整点后密集连打 10 次 + 稀疏补抢 5 次，每次可能重复建线程；线程名相同、无统一命名与异常兜底。
 * 本类提供一个单例有界池（固定 5 线程、daemon、带名称），把「提交 N 个任务、最多等 timeout、
 * 返回成功数」这段逻辑收敛，避免瞬时线程膨胀，也便于隔离单测并发上限。
 *
 * <p>不改变业务语义：仍是「勾选靠前的几件同时发」，仍是每线程独立 RPC，仍是超时后不再等待。
 */
public final class SecKillExecutor {

    public static final int DEFAULT_POOL_SIZE = 5;
    public static final long DEFAULT_JOIN_TIMEOUT_MS = 2_500L;

    private static final AtomicInteger THREAD_SEQ = new AtomicInteger(1);
    private static volatile ExecutorService POOL;

    private SecKillExecutor() {
    }

    /** 懒加载单例池；固定大小、daemon、可失败重建（被 shutdown 后）。 */
    public static synchronized ExecutorService pool() {
        if (POOL == null || POOL.isShutdown()) {
            ThreadFactory factory = runnable -> {
                Thread t = new Thread(runnable, "Sesame-SecKill-" + THREAD_SEQ.getAndIncrement());
                t.setDaemon(true);
                return t;
            };
            POOL = Executors.newFixedThreadPool(DEFAULT_POOL_SIZE, factory);
        }
        return POOL;
    }

    /**
     * 并发执行若干无返回任务，最多等待 {@code timeoutMs}，返回在超时前完成的任务数。
     *
     * <p>每个任务用独立 latch 追踪，单个任务抛异常不影响计数与其余任务；等待超时后不再阻塞调用方。
     * 这里接受 {@code List<Runnable>}，由调用方在 Runnable 内部处理 TodayLedger 绑定与记账。
     */
    public static int runAndWait(List<Runnable> tasks, long timeoutMs) {
        if (tasks == null || tasks.isEmpty()) {
            return 0;
        }
        int n = tasks.size();
        CountDownLatch latch = new CountDownLatch(n);
        AtomicInteger done = new AtomicInteger(0);
        ExecutorService executor = pool();
        for (Runnable task : tasks) {
            executor.execute(() -> {
                try {
                    if (task != null) {
                        task.run();
                    }
                } catch (Throwable ignored) {
                    // 单件失败不影响其他件；结果与埋点由调用方在 Runnable 内记录
                } finally {
                    done.incrementAndGet();
                    latch.countDown();
                }
            });
        }
        try {
            latch.await(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return done.get();
    }

    /** 并发上限（供单测断言有界，不暴露真实池实例）。 */
    public static int poolSize() {
        return DEFAULT_POOL_SIZE;
    }
}
