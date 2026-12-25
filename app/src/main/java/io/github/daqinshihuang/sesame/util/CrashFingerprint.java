package io.github.daqinshihuang.sesame.util;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 崩溃环境指纹（STEP 8.1）。
 *
 * <p>动机：现有 {@link HostCrashReporter#write} 只写 pid/线程/堆栈，缺支付宝版本、ROM、
 * 框架、最近执行模块，维护者常只收到「闪退」二字，无法复现。本类把可复现上下文拼成
 * 一段纯文本，供 crash 日志、事件时间线与诊断包共用。
 *
 * <p>硬性约束（崩溃路径专用）：
 * <ul>
 *   <li>所有采集项独立 try-catch，任一项失败只回退为 "?"，绝不影响堆栈落盘；</li>
 *   <li>不调用 {@link Log}（它受日志开关与初始化状态影响）；</li>
 *   <li>不做磁盘 IO、不联网、不反射宿主私有类，避免二次崩溃或阻塞；</li>
 *   <li>所有可能含账号/凭据的字段一律经 {@link #sanitize} 脱敏，禁止明文 token/openid。</li>
 * </ul>
 */
public final class CrashFingerprint {

    private static final Pattern PHONE = Pattern.compile("(?<!\\d)(1[3-9]\\d)(\\d{4})(\\d{4})(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("([A-Za-z0-9._%+-])[A-Za-z0-9._%+-]*@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
    private static final Pattern CREDENTIAL = Pattern.compile(
            "(?i)(token|openid|session|secret|password|cookie|authorization)\\s*[:=]\\s*[^\\s,;&}\"]+");

    private CrashFingerprint() {
    }

    /** 采集多行指纹块，直接追加到 crash.日期.log 头部。 */
    public static String capture() {
        StringBuilder sb = new StringBuilder(320);
        sb.append("----- 环境指纹 -----\n");
        sb.append("模块版本=").append(safe(() -> io.github.daqinshihuang.sesame.BuildConfig.VERSION_NAME));
        sb.append(" 支付宝版本=").append(safe(CrashFingerprint::alipayVersion));
        sb.append(" 进程=").append(safe(CrashFingerprint::processName));
        sb.append("\n");
        sb.append("机型=").append(safe(() -> android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL));
        sb.append(" Android=").append(safe(() -> String.valueOf(android.os.Build.VERSION.SDK_INT)));
        sb.append(" ROM=").append(safe(CrashFingerprint::rom));
        sb.append("\n");
        sb.append("框架=").append(safe(CrashFingerprint::framework));
        sb.append(" Root=").append(safe(CrashFingerprint::rootState));
        sb.append("\n");
        sb.append("账号=").append(safe(() -> sanitize(Log.currentAccountLabel())));
        sb.append(" 最近模块=").append(safe(() -> sanitize(HostCrashReporter.lastModule())));
        sb.append("\n");
        sb.append("--------------------\n");
        return sb.toString();
    }

    /** 单行紧凑指纹，供指标上报/聚类分组使用。 */
    public static String compact() {
        return "v=" + safe(() -> io.github.daqinshihuang.sesame.BuildConfig.VERSION_NAME)
                + "|alipay=" + safe(CrashFingerprint::alipayVersion)
                + "|sdk=" + safe(() -> String.valueOf(android.os.Build.VERSION.SDK_INT))
                + "|fw=" + safe(CrashFingerprint::framework)
                + "|rom=" + safe(CrashFingerprint::rom);
    }

    /** 脱敏：手机号、邮箱、常见凭据字段。纯函数，便于单元测试。 */
    public static String sanitize(String raw) {
        if (raw == null || raw.isEmpty()) {
            return "?";
        }
        String s = PHONE.matcher(raw).replaceAll("$1****$3");
        s = EMAIL.matcher(s).replaceAll("$1***@$2");
        s = CREDENTIAL.matcher(s).replaceAll("$1=***");
        return s;
    }

    private static String alipayVersion() {
        io.github.daqinshihuang.sesame.entity.AlipayVersion v =
                io.github.daqinshihuang.sesame.hook.ApplicationHook.getAlipayVersion();
        return v == null ? "?" : String.valueOf(v.getVersionString());
    }

    private static String processName() {
        String p = io.github.daqinshihuang.sesame.hook.ApplicationHook.processName;
        return p == null || p.isEmpty() ? "?" : p;
    }

    private static String rom() {
        String display = android.os.Build.DISPLAY;
        if (display == null || display.isEmpty()) {
            display = android.os.Build.ID;
        }
        return display == null ? "?" : display.replaceAll("[\\r\\n]", " ");
    }

    private static String framework() {
        // 传统 Xposed / LSPosed 都会提供 de.robv.android.xposed.XposedBridge；
        // libxposed API 102 提供 io.github.libxposed.api.XposedInterface。
        boolean legacy = classPresent("de.robv.android.xposed.XposedBridge");
        boolean libxposed = classPresent("io.github.libxposed.api.XposedInterface");
        if (libxposed && !legacy) {
            return "libxposed-102";
        }
        if (legacy) {
            int ver = -1;
            try {
                ver = (Integer) Class.forName("de.robv.android.xposed.XposedBridge")
                        .getMethod("getXposedVersion").invoke(null);
            } catch (Throwable ignored) {
            }
            return "Xposed-" + (ver > 0 ? ver : "?") + (libxposed ? "+libxposed" : "");
        }
        return "?";
    }

    private static String rootState() {
        String[] paths = {"/system/bin/su", "/system/xbin/su", "/sbin/su", "/vendor/bin/su"};
        for (String p : paths) {
            try {
                if (new java.io.File(p).exists()) {
                    return "yes";
                }
            } catch (Throwable ignored) {
            }
        }
        return "no/unknown";
    }

    private static boolean classPresent(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String safe(java.util.concurrent.Callable<String> supplier) {
        try {
            String v = supplier.call();
            if (v == null || v.trim().isEmpty()) {
                return "?";
            }
            return v.replaceAll("[\\r\\n]", " ").trim();
        } catch (Throwable ignored) {
            return "?";
        }
    }
}
