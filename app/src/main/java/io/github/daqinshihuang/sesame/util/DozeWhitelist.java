package io.github.daqinshihuang.sesame.util;

import android.content.Context;
import android.os.Build;
import android.os.PowerManager;

import java.util.concurrent.TimeUnit;

import io.github.daqinshihuang.sesame.ui.settings.AlipayRestartPolicy;
import io.github.daqinshihuang.sesame.ui.settings.DozeWhitelistPolicy;

/**
 * Doze（电源）白名单双通道：有 root 时用 deviceidle 命令静默加白，
 * 没有 root 由调用方退回系统授权页。
 *
 * <p>加白之后 {@link PowerManager#isIgnoringBatteryOptimizations(String)} 立即为 true，
 * 宿主不会再被 Doze 掐掉网络与唤醒闹钟。
 */
public final class DozeWhitelist {

    /** root 命令的超时：等授权弹窗时不能无限挂住调用线程 */
    private static final long COMMAND_TIMEOUT_SECONDS = 6L;

    private DozeWhitelist() {
    }

    /** 当前是否已在电源白名单里（Android 6 以下无此机制，视为已允许）。 */
    public static boolean isWhitelisted(Context context, String packageName) {
        if (context == null || packageName == null) {
            return false;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return true;
        }
        try {
            PowerManager manager = (PowerManager) context.getSystemService(Context.POWER_SERVICE);
            return manager != null && manager.isIgnoringBatteryOptimizations(packageName);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * root 通道加白。<b>会阻塞等待 su 授权与命令结束，必须在子线程调用。</b>
     *
     * @return true 表示命令执行后确认已在白名单；false 表示无 root 或执行失败，调用方应退回系统授权页
     */
    public static boolean grantWithRoot(Context context, String packageName) {
        if (context == null || packageName == null) {
            return false;
        }
        if (isWhitelisted(context, packageName)) {
            return true;
        }
        String command = DozeWhitelistPolicy.addCommand(packageName);
        for (String bin : AlipayRestartPolicy.rootShellCandidates()) {
            try {
                Process process = Runtime.getRuntime().exec(new String[]{bin, "-c", command});
                try {
                    process.getOutputStream().close();
                } catch (Throwable ignored) {
                    // 关不掉输入流不影响命令执行
                }
                if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    try {
                        process.destroy();
                    } catch (Throwable ignored) {
                    }
                    continue;
                }
                if (process.exitValue() == 0 && isWhitelisted(context, packageName)) {
                    return true;
                }
            } catch (Throwable t) {
                // 没有该 su 路径 / 授权被拒：继续试下一个
            }
        }
        return false;
    }
}
