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
    /**
     * 本轮执行状态文件：一轮开始时写入「运行中」，全部任务正常收尾后删除。
     * <p>进程被系统回收、或退后台/熄屏时宿主服务被销毁导致本轮被中断，这个文件会留下来：
     * 下次打开支付宝据此判定「上一轮没跑完」，回退 4 小时节流计时并立即补跑，
     * 而不是把被中断的一轮当成「刚跑过」继续等 4 小时。
     */
    private static final String ROUND_FILE = "app_open_round.txt";
    private static final int ROUND_RUNNING = 1;
    private static final int ROUND_INTERRUPTED = 2;

    /** 当前配置的最小触发间隔（毫秒），范围 1~72 小时，非法值回落默认 4 小时。 */
    public static long intervalMs() {
        // 优先直接读配置文件：宿主多进程/配置重载瞬间，内存里的 AppConfig 可能仍是默认 4 小时，
        // 会把用户设的 1 小时误判成 4 小时（日志出现「距上次执行不足 4 小时」）。
        Integer fromFile = readIntervalHoursFromFile();
        if (fromFile != null && fromFile >= 1 && fromFile <= 72) {
            return fromFile.longValue() * 60L * 60L * 1000L;
        }
        try {
            io.github.daqinshihuang.sesame.data.AppConfig cfg =
                    io.github.daqinshihuang.sesame.data.AppConfig.INSTANCE;
            // 冷启动时触发可能早于本进程的配置加载（多进程宿主）：此时 INSTANCE 还是默认值 4 小时，
            // 会把用户设置的 1 小时误判成 4 小时而跳过整轮。这里先确保配置已加载再读取。
            if (!cfg.isInit()) {
                io.github.daqinshihuang.sesame.data.AppConfig.load();
            }
            Integer hours = cfg.getAppOpenIntervalHours();
            if (hours == null || hours < 1 || hours > 72) {
                return DEFAULT_INTERVAL_MS;
            }
            return hours.longValue() * 60L * 60L * 1000L;
        } catch (Throwable t) {
            return DEFAULT_INTERVAL_MS;
        }
    }

    /** 直接从 appConfig.json 读取 appOpenIntervalHours（不依赖内存配置是否已加载），失败返回 null。 */
    private static Integer readIntervalHoursFromFile() {
        try {
            File f = new File(FileUtil.MAIN_DIRECTORY_FILE, "appConfig.json");
            if (!f.exists()) {
                return null;
            }
            String json = FileUtil.readFromFile(f);
            if (json == null || json.isEmpty()) {
                return null;
            }
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("\"appOpenIntervalHours\"\\s*:\\s*\"?(\\d{1,2})\"?")
                    .matcher(json);
            if (m.find()) {
                return Integer.parseInt(m.group(1));
            }
        } catch (Throwable ignored) {
        }
        return null;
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
                        int before = resumedCount;
                        resumedCount = Math.max(0, before - 1);
                        // 1 → 0：应用整体退到后台（熄屏也会走到这里）。只记录，不停止任务：
                        // 任务线程继续跑，后续若宿主服务被系统停掉也由 ApplicationHook 延后重载。
                        if (before == 1 && resumedCount == 0) {
                            try {
                                if (ModelTask.isAnyTaskRunning()) {
                                    io.github.daqinshihuang.sesame.util.Log.record("应用退到后台"
                                            + (isScreenOn() ? "" : "/屏幕熄灭")
                                            + "，任务继续执行不中断");
                                }
                            } catch (Throwable ignored) {
                            }
                        }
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
     * <p>申请前先检查上一轮是否被中断：被中断的一轮不算「跑过」，回退计时立即补跑。
     */
    public static synchronized boolean tryAcquire() {
        recoverInterruptedIfNeeded();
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

    // ==================== 本轮中断识别与补跑 ====================

    /** 当前进程 pid，用来判断「运行中」标记是不是上一次进程留下的。 */
    private static int currentPid() {
        try {
            return android.os.Process.myPid();
        } catch (Throwable t) {
            return -1;
        }
    }

    private static File roundFile() {
        return new File(FileUtil.MAIN_DIRECTORY_FILE, ROUND_FILE);
    }

    /** 读取本轮状态文件；格式：state|pid|startedAt|uid|reason，非法或不存在返回 null。 */
    private static String[] readRound() {
        try {
            File f = roundFile();
            if (!f.exists()) {
                return null;
            }
            String s = FileUtil.readFromFile(f).trim();
            if (s.isEmpty()) {
                return null;
            }
            String[] parts = s.split("\\|", 5);
            if (parts.length < 4) {
                f.delete();
                return null;
            }
            Integer.parseInt(parts[0]);
            Integer.parseInt(parts[1]);
            Long.parseLong(parts[2]);
            return parts;
        } catch (Throwable t) {
            return null;
        }
    }

    /** 本轮开始：写入「运行中」标记。 */
    public static synchronized void beginRound(String uid) {
        try {
            String line = ROUND_RUNNING + "|" + currentPid() + "|" + System.currentTimeMillis()
                    + "|" + (uid == null ? "" : uid) + "|";
            FileUtil.write2File(line, roundFile());
        } catch (Throwable t) {
            io.github.daqinshihuang.sesame.util.Log.printStackTrace(TAG + ".beginRound", t);
        }
    }

    /**
     * 本轮被停止/重载/切号中断：把「运行中」标记改成「已中断」。
     * <p>只把运行中的标记降级为已中断，不会覆盖已经中断/已完成的记录。
     */
    public static synchronized void markRoundInterrupted(String reason) {
        try {
            String[] parts = readRound();
            if (parts == null || Integer.parseInt(parts[0]) != ROUND_RUNNING) {
                return;
            }
            String safeReason = reason == null ? "" : reason.replace("|", "/").replace("\n", " ").replace("\r", " ");
            String line = ROUND_INTERRUPTED + "|" + parts[1] + "|" + parts[2] + "|" + parts[3] + "|" + safeReason;
            FileUtil.write2File(line, roundFile());
        } catch (Throwable t) {
            io.github.daqinshihuang.sesame.util.Log.printStackTrace(TAG + ".markRoundInterrupted", t);
        }
    }

    /** 本轮所有任务已正常结束：清掉标记，让 4 小时节流照常生效。 */
    public static synchronized void markRoundCompleted() {
        try {
            String[] parts = readRound();
            if (parts != null && Integer.parseInt(parts[0]) == ROUND_RUNNING) {
                File f = roundFile();
                if (f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
        } catch (Throwable t) {
            io.github.daqinshihuang.sesame.util.Log.printStackTrace(TAG + ".markRoundCompleted", t);
        }
    }

    /** 单个任务收尾后调用：若本轮已没有任务在跑且未被标记中断，则视为本轮正常结束。 */
    public static void onTaskFinished() {
        try {
            if (ModelTask.isAnyTaskRunning()) {
                return;
            }
            markRoundCompleted();
        } catch (Throwable ignored) {
        }
    }

    /** 派发循环结束后调用：任务全被跳过或同步任务已跑完时，同样视为本轮结束。 */
    public static void onDispatchFinished() {
        try {
            if (ModelTask.isAnyTaskRunning()) {
                return;
            }
            markRoundCompleted();
        } catch (Throwable ignored) {
        }
    }

    /**
     * 检查上一轮是否被中断（进程被杀/宿主服务销毁/退后台熄屏），是则回退节流计时。
     *
     * @return true 表示已按中断处理并重置了计时，本轮应立即补跑
     */
    public static synchronized boolean recoverInterruptedIfNeeded() {
        try {
            String[] parts = readRound();
            if (parts == null) {
                return false;
            }
            int state = Integer.parseInt(parts[0]);
            int pid = Integer.parseInt(parts[1]);
            long startedAt = Long.parseLong(parts[2]);
            String reason = parts.length > 4 ? parts[4] : "";
            boolean interrupted = false;
            String why = reason;
            if (state == ROUND_INTERRUPTED) {
                interrupted = true;
                if (why == null || why.isEmpty()) {
                    why = "任务被停止";
                }
            } else if (pid != currentPid()) {
                // 标记是上一个进程写的：上一轮跑到一半进程被系统回收了
                interrupted = true;
                why = "上次进程被系统回收（熄屏/退后台被清理）";
            } else if (!ModelTask.isAnyTaskRunning() && System.currentTimeMillis() - startedAt > 3000L) {
                // 同一进程里标记仍是运行中却已无任务在跑：异常收尾没清掉标记
                interrupted = true;
                why = "任务异常结束";
            }
            if (!interrupted) {
                return false;
            }
            clearLastRun();
            File f = roundFile();
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            io.github.daqinshihuang.sesame.util.Log.record(
                    "检测到上次执行被中断（" + why + "），已重置触发计时，本轮立即补跑");
            return true;
        } catch (Throwable t) {
            io.github.daqinshihuang.sesame.util.Log.printStackTrace(TAG + ".recoverInterrupted", t);
            return false;
        }
    }

    /** 清掉上次触发时间戳（视为从未执行），让本轮立刻可跑。 */
    private static void clearLastRun() {
        try {
            File f = new File(FileUtil.MAIN_DIRECTORY_FILE, LAST_RUN_FILE);
            if (f.exists()) {
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    // ==================== 宿主前后台与熄屏识别 ====================

    /** 当前宿主是否在前台（有 resumed 的 Activity）。 */
    public static boolean isHostForeground() {
        return resumedCount > 0;
    }

    /** 当前屏幕是否点亮（取不到时按点亮处理，避免误判）。 */
    public static boolean isScreenOn() {
        try {
            android.content.Context ctx = ApplicationHook.getContext();
            if (ctx == null) {
                return true;
            }
            android.os.PowerManager pm = (android.os.PowerManager) ctx.getSystemService(
                    android.content.Context.POWER_SERVICE);
            return pm == null || pm.isInteractive();
        } catch (Throwable t) {
            return true;
        }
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

    // ==================== 每日尝试次数（未完成补跑上限）====================

    /** 每个活动每天最多尝试次数：首轮 1 次 + 补跑 2 次。超过后当日不再重试，避免反复撞限流。 */
    public static final int MAX_ATTEMPTS_PER_DAY = 3;
    private static final String ATTEMPT_FLAG_PREFIX = "appopen::attempt::";

    /** 今日该活动已尝试次数（收尾时计数，跨天自动归零）。 */
    public static int getAttemptCountToday(ModelGroup group) {
        if (group == null) {
            return 0;
        }
        // 先走一次 hasFlagToday 触发当前账号状态加载，避免读到上一个账号的计数
        Status.hasFlagToday(DAILY_FLAG_PREFIX + group.getCode());
        return Status.getIntFlagToday(ATTEMPT_FLAG_PREFIX + group.getCode());
    }

    /** 记录该活动今日又完成了一次尝试，返回累计次数。 */
    public static int noteAttempt(ModelGroup group) {
        if (group == null) {
            return 0;
        }
        Status.hasFlagToday(DAILY_FLAG_PREFIX + group.getCode());
        int next = Status.getIntFlagToday(ATTEMPT_FLAG_PREFIX + group.getCode()) + 1;
        Status.setIntFlagToday(ATTEMPT_FLAG_PREFIX + group.getCode(), next);
        return next;
    }

    /** 今日该活动是否还可以补跑（尝试次数未达上限）。 */
    public static boolean canRetryToday(ModelGroup group) {
        return getAttemptCountToday(group) < MAX_ATTEMPTS_PER_DAY;
    }

    /**
     * 六个活动每日执行的固定顺序：森林 → 海洋 → 庄园（FARM，蚂蚁庄园喂鸡）→ 农场（ORCHARD，芭芭农场）
     * → 会员 → 金豆（GOLDENBEANS，金豆夺宝）。
     * <p>每次打开支付宝串行执行其中 2 个未完成的活动（ModelTask.TASKS_PER_OPEN）：
     * 第 1 次打开跑森林+海洋，第 2 次跑庄园+农场，第 3 次跑会员+金豆，每天打开 3 次即可全部完成。
     */
    public static final ModelGroup[] DAILY_ORDER = new ModelGroup[]{
            ModelGroup.FOREST, ModelGroup.OCEAN, ModelGroup.FARM, ModelGroup.ORCHARD, ModelGroup.MEMBER,
            ModelGroup.GOLDENBEANS
    };

    /** 森林与其余活动一致：每日一次（完成后同样写每日标记，避免每次满足间隔就重复跑）。 */
    public static boolean isForest(ModelGroup group) {
        return group == ModelGroup.FOREST;
    }
}
