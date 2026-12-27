package io.github.daqinshihuang.sesame.util;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 宿主未捕获异常捕获（STEP 8.1 增强版，可直接替换同名文件）。
 *
 * <p>相对原版的改动：
 * <ol>
 *   <li>crash.日期.log 头部嵌入 {@link CrashFingerprint#capture()} 环境指纹；</li>
 *   <li>增加 {@link #noteLastModule(String)}，记录崩溃前最后执行的模块，便于定位；</li>
 *   <li>崩溃时同步通知 {@link StabilityMetrics} 与 {@link HostStabilityRecorder} 记事件时间线；</li>
 *   <li>保留原语义：交还原处理器、不吞异常、不改变宿主崩溃行为；mirrorToErrorLog 不变。</li>
 * </ol>
 *
 * <p>所有增强均独立 try-catch，任何一项失败都不影响「堆栈落盘 + 交还原处理器」这条主路径。
 */
public final class HostCrashReporter {

    private static final AtomicBoolean installed = new AtomicBoolean();
    private static final AtomicReference<String> LAST_MODULE = new AtomicReference<>("");

    private HostCrashReporter() {
    }

    public static void install() {
        if (!installed.compareAndSet(false, true)) {
            return;
        }
        try {
            final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
            Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
                try {
                    write(thread, throwable);
                } catch (Throwable ignored) {
                }
                // 交还原处理器（系统/框架的崩溃上报与杀进程逻辑都在里面）
                if (previous != null) {
                    previous.uncaughtException(thread, throwable);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /** 由任务调度入口调用，记录「崩溃前最后在跑哪个模块」，供 crash 日志关联。传入 null 会清空。 */
    public static void noteLastModule(String module) {
        LAST_MODULE.set(module == null ? "" : CrashFingerprint.sanitize(module));
    }

    static String lastModule() {
        String m = LAST_MODULE.get();
        return m == null || m.isEmpty() ? "?" : m;
    }

    private static void write(Thread thread, Throwable throwable) {
        File dir = FileUtil.LOG_DIRECTORY_FILE;
        if (dir == null) {
            return;
        }
        if (!dir.exists() && !dir.mkdirs()) {
            return;
        }
        String day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        pw.println(time + " CRASH pid=" + android.os.Process.myPid()
                + " 线程=" + (thread == null ? "?" : thread.getName()));
        // 新增：环境指纹（崩溃路径专用，绝不抛异常）
        try {
            pw.print(CrashFingerprint.capture());
        } catch (Throwable ignored) {
        }
        // 崩溃时把执行强度与并发线程一并留档：非默认口径还要写明可能是自己开太猛
        try {
            pw.println("设置：" + io.github.daqinshihuang.sesame.data.StressHint.current());
            String hint = io.github.daqinshihuang.sesame.data.StressHint.blameHint();
            if (!hint.isEmpty()) {
                pw.println(hint);
            }
        } catch (Throwable ignored) {
        }
        if (throwable != null) {
            throwable.printStackTrace(pw);
        }
        pw.println("----------------------------------------");
        pw.flush();
        String text = sw.toString();
        // 崩溃路径上不走 Log 类：它受日志开关与初始化状态影响，可能把唯一的证据丢掉
        appendTo(new File(dir, "crash." + day + ".log"), text);
        // 同时并进「异常日志」当前分段：模块 App 的日志页能直接看、直接分享
        mirrorToErrorLog(dir, time, text);
        // 新增：计数与时间线
        try {
            StabilityMetrics.onCrash(CrashFingerprint.compact());
        } catch (Throwable ignored) {
        }
        try {
            HostStabilityRecorder.recordEvent("CRASH",
                    (throwable == null ? "?" : throwable.getClass().getSimpleName())
                            + " @ " + lastModule());
        } catch (Throwable ignored) {
        }
    }

    /** 追加到最新的 error 分段；没有分段就只留 crash 文件，不自行创建（命名规则归 Log 管） */
    private static void mirrorToErrorLog(File dir, String time, String text) {
        try {
            File[] segments = dir.listFiles((d, name) -> name.startsWith("error.") && name.endsWith(".log"));
            if (segments == null || segments.length == 0) {
                return;
            }
            File latest = null;
            for (File segment : segments) {
                if (latest == null || segment.lastModified() > latest.lastModified()) {
                    latest = segment;
                }
            }
            if (latest == null) {
                return;
            }
            String head = time.substring(11) + " ERROR: 宿主崩溃(未捕获异常)，堆栈如下";
            appendTo(latest, head + "\n" + text);
        } catch (Throwable ignored) {
        }
    }

    private static void appendTo(File file, String text) {
        try (OutputStreamWriter writer = new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8)) {
            writer.write(text);
        } catch (Throwable ignored) {
        }
    }
}
