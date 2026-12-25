package io.github.daqinshihuang.sesame.util;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Hook 回调异常防火墙（STEP 8.5）。
 *
 * <p>核心硬约束：<b>模块回调抛出的任何 Throwable 都绝不冒泡进支付宝调用栈</b>。
 * 传统 Xposed 后端 {@code LegacyXposedHookBackend} 原先没有 try-catch，
 * 回调里一个未捕获异常会直接带崩宿主；本类把它收敛成统一兜底 + 留证 + 限流。
 *
 * <p>与直接调用 Log.err 不同：本类独立写 hook_error.日期.log（带环境指纹），
 * 不受日志开关/初始化状态影响，且有频率上限避免异常风暴把磁盘写满。
 */
public final class HookExceptionFirewall {

    private static final long LOG_COOLDOWN_MS = 1_000L;
    private static final AtomicInteger TOTAL_CAUGHT = new AtomicInteger();
    private static final AtomicInteger LOGGED = new AtomicInteger();
    private static final AtomicLong LAST_LOG_MS = new AtomicLong();

    private HookExceptionFirewall() {
    }

    /** 包裹无返回值的 Hook 回调；异常被吞掉并记录，绝不外抛。 */
    public static void guard(String hookTag, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            onCaught(hookTag, t);
        }
    }

    /** 包裹有返回值的 Hook 回调；异常时返回 fallback，绝不外抛。 */
    public static <T> T guard(String hookTag, java.util.concurrent.Callable<T> action, T fallback) {
        try {
            return action.call();
        } catch (Throwable t) {
            onCaught(hookTag, t);
            return fallback;
        }
    }

    /** 仅记录回调异常，不改变宿主原有 exception/result 状态（用于 afterHookedMethod）。 */
    public static boolean onCaught(String hookTag, Throwable t) {
        TOTAL_CAUGHT.incrementAndGet();
        try {
            long now = System.currentTimeMillis();
            long last = LAST_LOG_MS.get();
            if (now - last >= LOG_COOLDOWN_MS && LAST_LOG_MS.compareAndSet(last, now)) {
                LOGGED.incrementAndGet();
                StringWriter sw = new StringWriter();
                PrintWriter pw = new PrintWriter(sw);
                pw.println("HOOK_CALLBACK_ERROR " + new java.util.Date()
                        + " hook=" + CrashFingerprint.sanitize(hookTag)
                        + " 次数=" + TOTAL_CAUGHT.get());
                pw.print(CrashFingerprint.capture());
                t.printStackTrace(pw);
                pw.println("----------------------------------------");
                pw.flush();
                DayFileAppender.append("hook_error", sw.toString());
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    public static int totalCaught() {
        return TOTAL_CAUGHT.get();
    }

    public static int loggedCount() {
        return LOGGED.get();
    }

    /** 供测试重置计数。 */
    static void resetForTest() {
        TOTAL_CAUGHT.set(0);
        LOGGED.set(0);
        LAST_LOG_MS.set(0);
    }
}
