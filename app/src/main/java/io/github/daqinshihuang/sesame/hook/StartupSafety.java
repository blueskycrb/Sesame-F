package io.github.daqinshihuang.sesame.hook;

import android.content.Context;

import io.github.daqinshihuang.sesame.util.CrashFingerprint;
import io.github.daqinshihuang.sesame.util.HostCrashReporter;
import io.github.daqinshihuang.sesame.util.HostStabilityRecorder;
import io.github.daqinshihuang.sesame.util.StabilityMetrics;

/**
 * 统一启动安全基建（STEP 8.7）。
 *
 * <p>把原先散落、各模块自发实现的止血设施收敛为单一幂等入口，在双入口最早时机调用：
 * <ol>
 *   <li>{@link HostCrashReporter#install()}：宿主未捕获异常留证（带环境指纹）；</li>
 *   <li>{@link HostStabilityRecorder#install(Context)}：ANR 心跳 + 低内存 + 事件时间线；</li>
 *   <li>{@link StabilityMetrics#onBoot()}：启动次数计数；</li>
 *   <li>启动风暴联动：若 {@link ApplicationHook#bootStormDetected} 为真，记录降级事件，
 *       由调度侧仅保留核心模块（见 patches/ApplicationHook.patch）。</li>
 * </ol>
 *
 * <p>每一子项独立 try-catch：任一安装失败不影响其余项，更不影响宿主启动。
 */
public final class StartupSafety {

    private static volatile boolean installed = false;

    private StartupSafety() {
    }

    /** 幂等安装；appContext 可为 null（早期 hook 阶段尚未拿到 Application 时也可先装崩溃留证）。 */
    public static void install(Context appContext) {
        if (installed) {
            return;
        }
        installed = true;
        try {
            HostCrashReporter.install();
        } catch (Throwable ignored) {
        }
        try {
            if (appContext != null) {
                HostStabilityRecorder.install(appContext.getApplicationContext());
            }
        } catch (Throwable ignored) {
        }
        try {
            StabilityMetrics.onBoot();
        } catch (Throwable ignored) {
        }
        try {
            // 反射读取现有字段，避免依赖新增方法，保证代码包拷入即可编译
            java.lang.reflect.Field f = ApplicationHook.class.getDeclaredField("bootStormDetected");
            f.setAccessible(true);
            if (f.getBoolean(null)) {
                HostStabilityRecorder.recordEvent("STORM", "启动风暴命中，降级为仅核心模块");
            }
        } catch (Throwable ignored) {
        }
        try {
            HostStabilityRecorder.recordEvent("BOOT", "StartupSafety installed fp=" + CrashFingerprint.compact());
        } catch (Throwable ignored) {
        }
    }

    public static boolean isInstalled() {
        return installed;
    }

    /** 供单元测试重置。 */
    static void resetForTest() {
        installed = false;
    }
}
