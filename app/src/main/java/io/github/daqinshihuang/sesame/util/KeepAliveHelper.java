package io.github.daqinshihuang.sesame.util;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import java.util.List;

/**
 * 宿主进程唤醒工具：优先向已导出的静态接收器发送显式广播，
 * 所有广播目标都不可用时再回退到应用启动入口。
 *
 * <p>接收器目标由调用方按宿主版本提供；只负责单次唤醒，不运行轮询或心跳任务。
 */
public final class KeepAliveHelper {

    /** 宿主包名：闹钟恢复与巡检都要拉起它，集中在这里避免两处各写一份。 */
    public static final String HOST_PACKAGE = "com.eg.android.AlipayGphone";

    /** 日志输出，由调用方决定写入位置。 */
    public interface Sink {
        void log(String message);
    }

    /** 一个可用于静默拉起的显式广播目标。 */
    public static final class WakeTarget {
        private final ComponentName component;
        private final String action;

        public WakeTarget(String packageName, String className, String action) {
            this.component = new ComponentName(packageName, className);
            this.action = action;
        }
    }

    private KeepAliveHelper() {
    }

    /**
     * 宿主上可用于静默拉起的已导出接收器。
     * <p>闹钟恢复与低频巡检共用这一份，避免两处各维护一套目标后逐渐失配。
     */
    public static List<WakeTarget> hostWakeTargets() {
        List<WakeTarget> targets = new java.util.ArrayList<>();
        targets.add(new WakeTarget(HOST_PACKAGE,
                "com.alipay.mobile.security.widget.receiver.WidgetJSAddReceiver",
                "com.alipay.widget.js.add"));
        targets.add(new WakeTarget(HOST_PACKAGE,
                "com.alipay.android.msp.core.component.CertPayReceiver",
                "com.alipay.android.app.pay.certpay"));
        return targets;
    }

    /** 直接尝试拉起目标应用；供静态闹钟恢复入口复用。 */
    public static void wake(Context context, String otherPackage,
                            List<WakeTarget> wakeTargets, Sink sink) {
        String lastError = null;
        boolean anySent = false;
        StringBuilder missed = new StringBuilder();
        if (wakeTargets != null) {
            // 逐个发送而不是命中即停：不同版本里可用的接收器不同；
            // 但只有组件真实存在才算“已发送”——向清单里不存在的组件发广播不会抛异常、
            // 会被系统静默丢弃，若不校验就会误判已发送，从而跳过下面的 startActivity 兜底。
            for (WakeTarget target : wakeTargets) {
                try {
                    if (sendWakeBroadcast(context, target)) {
                        anySent = true;
                    } else {
                        if (missed.length() > 0) {
                            missed.append(", ");
                        }
                        missed.append(target.component.getClassName());
                    }
                } catch (Throwable t) {
                    lastError = t.getClass().getSimpleName() + " " + t.getMessage();
                }
            }
        }
        if (anySent) {
            if (missed.length() > 0) {
                sink.log("已发送静默唤醒广播（部分接收器不存在: "
                        + missed + "）");
            } else {
                sink.log("已发送静默唤醒广播");
            }
            return;
        }
        if (lastError != null) {
            sink.log("静默唤醒广播被拒绝: " + lastError);
        } else if (missed.length() > 0) {
            sink.log("静默唤醒接收器不存在（" + missed + "），改为启动对方界面");
        }
        // 静默方式都不可用时，最后尝试启动对端界面
        Intent launch;
        try {
            launch = context.getPackageManager().getLaunchIntentForPackage(otherPackage);
        } catch (Throwable t) {
            launch = null;
        }
        if (launch == null) {
            sink.log("无法获取对方启动入口，可能受应用可见性限制");
            return;
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            context.startActivity(launch);
            sink.log("静默唤醒失败，已尝试启动对方界面");
        } catch (Throwable t) {
            sink.log("启动失败: " + t.getClass().getSimpleName() + " " + t.getMessage());
        }
    }

    /**
     * 显式广播到对方已导出的接收器。
     * FLAG_INCLUDE_STOPPED_PACKAGES 允许投递给被停止的应用，这是能拉起被杀进程的关键。
     *
     * @return 组件存在且广播已提交返回 true；组件不存在（被新版本移除 / 禁用）返回 false，
     * 此时调用方不能算作“已发送”，必须走启动界面兜底，否则对方进程永远拉不起来。
     */
    private static boolean sendWakeBroadcast(Context context, WakeTarget target) {
        // 先确认接收器组件真实存在：向清单中不存在的组件发广播不会抛异常、会被静默丢弃，
        // 必须显式校验，否则无法区分“真的发出去了”和“被系统吃掉了”。
        try {
            context.getPackageManager().getReceiverInfo(target.component, 0);
        } catch (android.content.pm.PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
        Intent intent = new Intent();
        intent.setComponent(target.component);
        if (target.action != null && !target.action.isEmpty()) {
            intent.setAction(target.action);
        }
        intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        try {
            context.sendBroadcast(intent);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

}
