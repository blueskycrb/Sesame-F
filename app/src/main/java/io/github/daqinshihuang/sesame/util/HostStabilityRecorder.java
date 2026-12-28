package io.github.daqinshihuang.sesame.util;

import android.content.ComponentCallbacks2;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 宿主稳定性事件记录（STEP 8.2）。
 *
 * <p>解决「用户报闪退，crash.log 却一片空白」的盲区：很多闪退并非 Java 未捕获异常，
 * 而是 ANR 被系统杀、低内存回收、风控重启——{@link Thread.UncaughtExceptionHandler} 抓不到。
 * 本类做三件事：
 * <ol>
 *   <li>主线程心跳 Watchdog：距上次心跳超过阈值即写 anr.*.log，记录疑似 ANR 前兆；</li>
 *   <li>onTrimMemory 回调：记录内存水位到 memory.*.log；</li>
 *   <li>统一事件时间线 stability.*.log：把 CRASH / ANR / MEMORY / BOOT / STORM 串起来，
 *       与启动风暴 boot_starts.txt 关联，避免把「被系统杀」当成「Java 崩溃」查。</li>
 * </ol>
 *
 * <p>全程独立 try-catch、只写文件、不碰宿主业务，安装失败不影响宿主运行。
 */
public final class HostStabilityRecorder implements ComponentCallbacks2 {

    private static final String TAG = "HostStabilityRecorder";
    private static final long ANR_HEARTBEAT_MS = 5_000L;
    private static final long ANR_REPORT_COOLDOWN_MS = 30_000L;

    private static final AtomicBoolean installed = new AtomicBoolean();
    private static volatile long lastAnrReportMs = 0L;
    private static volatile HostStabilityRecorder singleton;

    /** 同类事件折叠窗口：宿主正常控制流可能短时间内重复抛出上万次同类异常，
     *  逐条落盘会在几十秒内写满单文件上限，把真正的崩溃记录挤掉 */
    private static final long EVENT_FOLD_WINDOW_MS = 10_000L;
    /** 折叠次数达到这个量级才回写一行汇总，少量重复直接静默 */
    private static final int EVENT_FOLD_REPORT_MIN = 20;
    private static final Object EVENT_LOCK = new Object();
    private static String foldKey;
    private static String foldKind;
    private static String foldDetail;
    private static int foldCount;
    private static long foldLastAt;

    private HostStabilityRecorder() {
    }

    /** 在宿主 Application 上下文中安装一次；幂等。 */
    public static void install(Context appContext) {
        if (!installed.compareAndSet(false, true)) {
            return;
        }
        try {
            HostStabilityRecorder recorder = new HostStabilityRecorder();
            singleton = recorder;
            if (appContext != null) {
                appContext.registerComponentCallbacks(recorder);
            }
            startAnrWatchdog();
            recordEvent("BOOT", "stability recorder installed");
        } catch (Throwable ignored) {
        }
    }

    /**
     * 主线程阻塞探针：自己排队、自己对比「应该跑的时间」和「实际跑的时间」。
     * <p>不依赖外部心跳调用——没人调用心跳时会把正常运行误报成 ANR，那是噪音不是证据。
     * 排队任务被推迟多久，就是主线程被卡了多久。
     */
    private static void startAnrWatchdog() {
        try {
            final Handler main = new Handler(Looper.getMainLooper());
            main.postDelayed(new Runnable() {
                private long expected = android.os.SystemClock.uptimeMillis() + ANR_HEARTBEAT_MS;

                @Override
                public void run() {
                    try {
                        long now = android.os.SystemClock.uptimeMillis();
                        long drift = now - expected;
                        if (drift > 3_000L && System.currentTimeMillis() - lastAnrReportMs > ANR_REPORT_COOLDOWN_MS) {
                            lastAnrReportMs = System.currentTimeMillis();
                            String detail = "主线程阻塞约 " + drift + "ms（疑似 ANR）";
                            DayFileAppender.append("anr", detail + "\n" + CrashFingerprint.capture());
                            recordEvent("ANR", detail);
                            StabilityMetrics.onAnr(CrashFingerprint.compact());
                        }
                        expected = now + ANR_HEARTBEAT_MS;
                    } catch (Throwable ignored) {
                    } finally {
                        main.postDelayed(this, ANR_HEARTBEAT_MS);
                    }
                }
            }, ANR_HEARTBEAT_MS);
        } catch (Throwable ignored) {
        }
    }

    /** 写统一事件时间线；纯落盘、无 Log 依赖。 */
    public static void recordEvent(String kind, String detail) {
        try {
            String rawKind = kind == null ? "EVENT" : kind;
            String rawDetail = detail == null ? "" : detail.replaceAll("[\\r\\n]", " ");
            String key = rawKind + "|" + rawDetail;
            long now = SystemClock.elapsedRealtime();
            synchronized (EVENT_LOCK) {
                if (key.equals(foldKey) && now - foldLastAt <= EVENT_FOLD_WINDOW_MS) {
                    foldCount++;
                    foldLastAt = now;
                    return;
                }
                flushFolded();
                foldKey = key;
                foldKind = rawKind;
                foldDetail = rawDetail;
                foldCount = 0;
                foldLastAt = now;
            }
            writeEvent(rawKind, rawDetail, "");
        } catch (Throwable ignored) {
        }
    }

    /** 折叠段结束时补一行汇总，说明中间省略了多少条（调用方需持有 {@link #EVENT_LOCK}） */
    private static void flushFolded() {
        if (foldKey == null || foldCount < EVENT_FOLD_REPORT_MIN) {
            return;
        }
        writeEvent(foldKind, foldDetail, "（同类事件 " + foldCount + " 次已折叠）");
    }

    private static void writeEvent(String kind, String detail, String note) {
        try {
            String time = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
            String safeKind = kind == null ? "EVENT" : kind.replaceAll("[^A-Z0-9_]", "");
            String safeDetail = CrashFingerprint.sanitize(detail == null ? "" : detail.replaceAll("[\\r\\n]", " "));
            String line = time + " [" + safeKind + "] pid=" + android.os.Process.myPid()
                    + " " + safeDetail + note + "\n";
            DayFileAppender.append("stability", line);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onTrimMemory(int level) {
        try {
            String label = levelName(level);
            String detail = "onTrimMemory level=" + level + "(" + label + ")";
            DayFileAppender.append("memory", detail + "\n" + CrashFingerprint.capture());
            recordEvent("MEMORY", detail);
            StabilityMetrics.onLowMemory(level);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
    }

    @Override
    public void onLowMemory() {
        try {
            String detail = "onLowMemory 系统低内存告警";
            DayFileAppender.append("memory", detail + "\n" + CrashFingerprint.capture());
            recordEvent("MEMORY", detail);
            StabilityMetrics.onLowMemory(ComponentCallbacks2.TRIM_MEMORY_COMPLETE);
        } catch (Throwable ignored) {
        }
    }

    static String levelName(int level) {
        switch (level) {
            case ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL:
                return "RUNNING_CRITICAL";
            case ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW:
                return "RUNNING_LOW";
            case ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE:
                return "RUNNING_MODERATE";
            case ComponentCallbacks2.TRIM_MEMORY_COMPLETE:
                return "COMPLETE";
            case ComponentCallbacks2.TRIM_MEMORY_MODERATE:
                return "MODERATE";
            case ComponentCallbacks2.TRIM_MEMORY_BACKGROUND:
                return "BACKGROUND";
            case ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN:
                return "UI_HIDDEN";
            default:
                return "UNKNOWN";
        }
    }
}
