package io.github.daqinshihuang.sesame.util;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;

import java.util.List;

import io.github.daqinshihuang.sesame.ui.settings.ProcessExitPolicy;

/**
 * 把「支付宝上一次是怎么死的」写进运行日志。
 *
 * <p>只在宿主进程里调用：注入进程的 UID 就是宿主 UID，
 * {@link ActivityManager#getHistoricalProcessExitReasons(String, int, int)} 查自己包不需要额外权限；
 * 模块 App 进程查宿主包要 DUMP 权限，普通用户拿不到。
 *
 * <p>按最近的退出时间戳去重：同一次死亡只记一条，重载/切号不会刷屏。
 */
public final class ProcessExitRecorder {

    private static final String PREFS = "sesame_f_exit_reasons";
    private static final String KEY_LAST_TS = "last_exit_ts";
    /** 最多回看几条：只要最近的一条有信息量，多取几条用于跳过重启风暴中的重复项 */
    private static final int MAX_REASONS = 5;

    private ProcessExitRecorder() {
    }

    /** 记录一条最新的进程死因；没有新的退出记录时什么都不写。 */
    public static void record(Context context) {
        if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        try {
            ActivityManager manager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            if (manager == null) {
                return;
            }
            List<ApplicationExitInfo> reasons =
                    manager.getHistoricalProcessExitReasons(null, 0, MAX_REASONS);
            if (reasons == null || reasons.isEmpty()) {
                return;
            }
            android.content.SharedPreferences prefs =
                    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
            long lastLogged = prefs.getLong(KEY_LAST_TS, 0L);
            ApplicationExitInfo newest = null;
            for (ApplicationExitInfo info : reasons) {
                if (info == null || info.getTimestamp() <= lastLogged) {
                    continue;
                }
                if (newest == null || info.getTimestamp() > newest.getTimestamp()) {
                    newest = info;
                }
            }
            if (newest == null) {
                return;
            }
            StringBuilder description = new StringBuilder();
            CharSequence detail = newest.getDescription();
            if (detail != null && detail.length() > 0) {
                description.append(detail);
            }
            if (newest.getProcessName() != null) {
                if (description.length() > 0) {
                    description.append(", ");
                }
                description.append("进程=").append(newest.getProcessName());
            }
            Log.record(ProcessExitPolicy.format(newest.getTimestamp(), newest.getReason(),
                    description.toString(), newest.getImportance()));
            prefs.edit().putLong(KEY_LAST_TS, newest.getTimestamp()).apply();
        } catch (Throwable t) {
            // 系统不给历史记录（部分厂商裁剪）时静默跳过，不能影响启动链路
        }
    }
}
