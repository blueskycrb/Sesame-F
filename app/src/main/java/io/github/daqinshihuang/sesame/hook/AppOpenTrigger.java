package io.github.daqinshihuang.sesame.hook;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.util.Log;

import java.io.File;

import io.github.daqinshihuang.sesame.data.ModelGroup;
import io.github.daqinshihuang.sesame.data.task.ModelTask;
import io.github.daqinshihuang.sesame.util.FileUtil;
import io.github.daqinshihuang.sesame.util.Status;

/**
 * 精简版触发入口：用「打开支付宝（应用回到前台）」替代原来的定时周期执行。
 *
 * <p>规则（对应需求）：
 * <ul>
 *   <li>应用从后台回到前台（或冷启动）时触发一轮；</li>
 *   <li>4 小时节流：距上次触发不足 4 小时不跑，避免短时间内反复打开反复执行；</li>
 *   <li>森林每次触发都跑（内部可多次收能量）；</li>
 *   <li>海洋 / 庄园 / 农场 / 会员每天只跑一次（按账号的 status 每日标记）。</li>
 * </ul>
 *
 * <p>4 小时时间戳落盘在共享目录，跨进程、跨重启保持；不随 Status 的每日重置清空，
 * 因此「晚上 22:00 跑过、次日 01:00 再打开」也不会因跨天而误判为已满 4 小时。
 */
public final class AppOpenTrigger {

    private static final String TAG = "AppOpenTrigger";
    /** 默认节流窗口（4 小时）；实际值由用户在设置页配置，见 intervalMs()。 */
    private static final long DEFAULT_INTERVAL_MS = 4L * 60L * 60L * 1000L;
    /** 上次触发的时间戳文件（设备级，不按账号） */
    private static final String LAST_RUN_FILE = "app_open_last_run.txt";

    /** 当前配置的最小触发间隔（毫秒），范围 1~72 小时，非法值回落默认 4 小时。 */
    public static long intervalMs() {
        try {
            Integer hours = io.github.daqinshihuang.sesame.data.AppConfig.INSTANCE.getAppOpenIntervalHours();
            if (hours == null || hours < 1 || hours > 72) {
                return DEFAULT_INTERVAL_MS;
            }
            return hours.longValue() * 60L * 60L * 1000L;
        } catch (Throwable t) {
            return DEFAULT_INTERVAL_MS;
        }
    }

    /** 每日一次的标记前缀，存进按账号隔离的 status.json */
    private static final String DAILY_FLAG_PREFIX = "appopen::daily::";

    private static volatile boolean callbackRegistered = false;
    /** 前台 Activity 计数：从 0 → 1 视为「应用进入前台」 */
    private static volatile int resumedCount = 0;

    private AppOpenTrigger() {
    }

    /**
     * 在宿主主进程注册生命周期回调。放在 {@link ApplicationHook#initializeHostContext} 里调用，
     * 此时 context 已是支付宝 Application。重复调用安全。
     */
    public static void install(Application app) {
        if (app == null || callbackRegistered) {
            return;
        }
        synchronized (AppOpenTrigger.class) {
            if (callbackRegistered) {
                return;
            }
            try {
                app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                    @Override
                    public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                    }

                    @Override
                    public void onActivityStarted(Activity activity) {
                    }

                    @Override
                    public void onActivityResumed(Activity activity) {
                        int before = resumedCount;
                        resumedCount = before + 1;
                        // 0 → 1：应用从后台回到前台（含冷启动第一帧）
                        if (before == 0) {
                            onAppForeground();
                        }
                    }

                    @Override
                    public void onActivityPaused(Activity activity) {
                        resumedCount = Math.max(0, resumedCount - 1);
                    }

                    @Override
                    public void onActivityStopped(Activity activity) {
                    }

                    @Override
                    public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
                    }

                    @Override
                    public void onActivityDestroyed(Activity activity) {
                    }
                });
                callbackRegistered = true;
            } catch (Throwable t) {
                io.github.daqinshihuang.sesame.util.Log.printStackTrace(
                        TAG + ".install", t);
            }
        }
    }

    /** 应用进入前台。异步执行，绝不阻塞宿主主线程。 */
    private static void onAppForeground() {
        io.github.daqinshihuang.sesame.util.Log.record("打开支付宝，检查是否触发任务");
        dispatch();
    }

    /**
     * 供 LauncherActivity.onResume 主动调用（冷启动时 lifecycle 回调可能尚未安装，
     * 作为双保险）。内部原子节流保证与 lifecycle 回调、冷启动链路都不会重复执行。
     */
    public static void triggerFromLauncher() {
        dispatch();
    }

    /** 后台线程起一轮，等初始化就绪后再跑。 */
    private static void dispatch() {
        Thread t = new Thread(() -> {
            try {
                // 等初始化完成：冷启动时 Application.attach 先于 Service.onCreate，
                // init 还没置位时直接触发会拿到空模型数组
                if (!waitForInit()) {
                    return;
                }
                ModelTask.startAllTaskOnAppOpen();
            } catch (Throwable th) {
                io.github.daqinshihuang.sesame.util.Log.printStackTrace(
                        TAG + ".dispatch", th);
            }
        }, "Sesame-AppOpenTrigger");
        t.setDaemon(true);
        t.start();
    }

    /** 最多等 8 秒，等 ApplicationHook 完成初始化。 */
    private static boolean waitForInit() {
        long deadline = System.currentTimeMillis() + 8_000L;
        while (System.currentTimeMillis() < deadline) {
            if (ApplicationHook.isInit()) {
                return true;
            }
            try {
                Thread.sleep(200L);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        io.github.daqinshihuang.sesame.util.Log.record("等待初始化超时，本次不触发");
        return false;
    }

    // ==================== 4 小时节流时间戳 ====================

    /** 上次触发时间；0 或读取失败表示从未触发过。 */
    public static long getLastRunAt() {
        try {
            File f = new File(FileUtil.MAIN_DIRECTORY_FILE, LAST_RUN_FILE);
            if (!f.exists()) {
                return 0L;
            }
            String s = FileUtil.readFromFile(f).trim();
            return s.isEmpty() ? 0L : Long.parseLong(s);
        } catch (Throwable t) {
            return 0L;
        }
    }

    /** 写入本次触发时间戳。 */
    public static void markRunNow() {
        try {
            File f = new File(FileUtil.MAIN_DIRECTORY_FILE, LAST_RUN_FILE);
            FileUtil.write2File(String.valueOf(System.currentTimeMillis()), f);
        } catch (Throwable t) {
            io.github.daqinshihuang.sesame.util.Log.printStackTrace(
                    TAG + ".markRunNow", t);
        }
    }

    /** 是否距上次执行已满 4 小时。 */
    public static boolean isIntervalPassed() {
        long last = getLastRunAt();
        return last <= 0L || System.currentTimeMillis() - last >= intervalMs();
    }

    /**
     * 原子地「申请本轮执行权」：距上次执行已满配置间隔则落时间戳并返回 true，
     * 否则返回 false。冷启动链路与前台事件可能并发，用 synchronized 保证
     * 同一时刻只有一个线程拿到执行权，避免重复跑两轮。
     */
    public static synchronized boolean tryAcquire() {
        if (!isIntervalPassed()) {
            return false;
        }
        markRunNow();
        return true;
    }

    /** 距下次可执行还剩多少毫秒（供通知/日志展示，0 表示现在可执行）。 */
    public static long remainingMs() {
        long last = getLastRunAt();
        if (last <= 0L) {
            return 0L;
        }
        return Math.max(0L, intervalMs() - (System.currentTimeMillis() - last));
    }

    // ==================== 每日一次标记（森林除外）====================

    /** 该模块今日是否已跑过（仅海洋/庄园/农场/会员使用）。 */
    public static boolean isDailyDone(ModelGroup group) {
        if (group == null) {
            return false;
        }
        return Status.hasFlagToday(DAILY_FLAG_PREFIX + group.getCode());
    }

    /** 标记该模块今日已跑。 */
    public static void markDailyDone(ModelGroup group) {
        if (group == null) {
            return;
        }
        Status.flagToday(DAILY_FLAG_PREFIX + group.getCode());
    }

    /** 森林每次都跑，不受每日标记约束。 */
    public static boolean isForest(ModelGroup group) {
        return group == ModelGroup.FOREST;
    }
}
