package io.github.daqinshihuang.sesame.ui.settings;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * 设置页「重启支付宝」按钮的判定：root 探测路径、命令拼接与提示文案。
 *
 * <p>基线只在 {@code /system/bin/su} 上探测 root，且探不到时静默失败：
 * 小米等未授权 root 的设备上点了没反应，用户以为按钮坏了。
 * 这里把「试哪些 su 路径」「怎么判断真的是 root」「拿到什么结果说什么话」抽成纯函数，
 * 便于单测覆盖；真正的进程操作在 {@code AlipayRestart} 里。
 */
public final class AlipayRestartPolicy {

    /** 未 root 且连支付宝都拉不起来时的兜底提示 */
    private static final String FAILED_TEXT = "重启失败，请手动打开支付宝";

    private AlipayRestartPolicy() {
    }

    /** 常见 root shell 路径，按顺序尝试：KernelSU / Magisk / 系统 su / 调试 ramdisk。 */
    public static List<String> rootShellCandidates() {
        return Collections.unmodifiableList(Arrays.asList(
                "/system/bin/su",
                "su",
                "/debug_ramdisk/su",
                "/sbin/su",
                "/data/adb/ksu/bin/su"
        ));
    }

    /**
     * 探测输出是否真的是 root 身份。
     *
     * <p>只看「命令有没有执行」不够：普通 App UID 也能跑 {@code su -c id} 里的 shell，
     * 但拿不到 uid=0，此时执行 {@code am force-stop} 会静默失败。
     */
    public static boolean isRootIdentity(String output) {
        return output != null && output.contains("uid=0");
    }

    /** 强制结束支付宝并在 1.5 秒后重新拉起（整条命令在 root shell 里执行）。 */
    public static String forceStopStartCommand(String packageName, String component) {
        return "am force-stop " + packageName + " >/dev/null 2>&1; "
                + "sleep 1.5; "
                + "am start -n " + component + " >/dev/null 2>&1";
    }

    /** 点击后的第一句提示：root 探测可能要等授权，先告诉用户已经受理。 */
    public static String toastRestarting() {
        return "正在重启支付宝…";
    }

    /** 结果提示：ok=是否真的执行成功，root=本次是否用上了 root。 */
    public static String resultText(boolean ok, boolean root) {
        if (!ok) {
            return FAILED_TEXT;
        }
        return root ? "正在强制重启支付宝…" : "已通过模块重载重启支付宝（未 root）";
    }
}
