package io.github.daqinshihuang.sesame.ui.miuix

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import io.github.daqinshihuang.sesame.ui.HostBridge
import io.github.daqinshihuang.sesame.ui.settings.AlipayRestartPolicy
import io.github.daqinshihuang.sesame.util.Log
import io.github.daqinshihuang.sesame.util.ToastUtil
import java.util.concurrent.TimeUnit

/**
 * 「重启支付宝」：有 root 就强制结束再拉起，没有 root 就发模块重载广播并把支付宝拉到前台。
 *
 * <p>整条链路放在子线程：root 探测可能要等授权、force-stop 要等命令结束，
 * 压在 UI 线程会表现为「点了没反应」，甚至 ANR。
 */
internal object AlipayRestart {

    private const val ALIPAY_PACKAGE = "com.eg.android.AlipayGphone"

    /** 取不到启动入口时直接指定登录 Activity，与宿主启动入口一致 */
    private const val ALIPAY_LOGIN_COMPONENT =
        "$ALIPAY_PACKAGE/com.eg.android.AlipayGphone.AlipayLogin"

    /** 单条 su 探测的超时：等授权时不能无限挂住 */
    private const val ROOT_PROBE_TIMEOUT_SECONDS = 3L

    /** force-stop + sleep 1.5 + start 的整条命令超时 */
    private const val COMMAND_TIMEOUT_SECONDS = 8L

    fun restart(context: Context) {
        val app = context.applicationContext
        ToastUtil.show(app, AlipayRestartPolicy.toastRestarting())
        Thread({
            val hasRoot = isRootAvailable()
            val ok = if (hasRoot && forceStopAndStart(component(app))) {
                Log.i("重启支付宝", "已通过 root 强制重启支付宝")
                true
            } else {
                // 没有可用 root：不再假装成功，改为重载模块并拉起支付宝
                reloadWithoutRoot(app)
            }
            Handler(Looper.getMainLooper()).post {
                ToastUtil.show(app, AlipayRestartPolicy.resultText(ok, hasRoot))
            }
        }, "Sesame-RestartAlipay").start()
    }

    /** 启动入口：launcher intent 优先，取不到再指定登录 Activity。 */
    private fun component(context: Context): String {
        return runCatching {
            context.packageManager.getLaunchIntentForPackage(ALIPAY_PACKAGE)?.component?.flattenToString()
        }.getOrNull() ?: ALIPAY_LOGIN_COMPONENT
    }

    /** 逐个尝试常见 su 路径，只有输出里带 uid=0 才算拿到 root。 */
    private fun isRootAvailable(): Boolean {
        for (bin in AlipayRestartPolicy.rootShellCandidates()) {
            try {
                val p = Runtime.getRuntime().exec(arrayOf(bin, "-c", "id"))
                try {
                    p.outputStream.close()
                } catch (_: Throwable) {
                }
                if (!p.waitFor(ROOT_PROBE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    runCatching { p.destroy() }
                    continue
                }
                val text = p.inputStream.bufferedReader().use { it.readText() }
                Log.i("重启支付宝", "root 探测 $bin exit=${p.exitValue()} out=${text.trim()}")
                if (p.exitValue() == 0 && AlipayRestartPolicy.isRootIdentity(text)) {
                    return true
                }
            } catch (t: Throwable) {
                Log.i("重启支付宝", "root 探测异常 $bin：${t.message}")
            }
        }
        return false
    }

    /**
     * 在 root shell 里执行 force-stop + start。
     *
     * <p>必须等命令结束再看退出码：普通 UID 执行 {@code am force-stop} 会立刻返回非 0，
     * 只有真正执行成功才返回 0，否则要转去无 root 的兜底路径。
     */
    private fun forceStopAndStart(component: String): Boolean {
        val cmd = AlipayRestartPolicy.forceStopStartCommand(ALIPAY_PACKAGE, component)
        for (bin in AlipayRestartPolicy.rootShellCandidates()) {
            try {
                val p = Runtime.getRuntime().exec(arrayOf(bin, "-c", cmd))
                try {
                    p.outputStream.close()
                } catch (_: Throwable) {
                }
                if (!p.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                    runCatching { p.destroy() }
                    Log.i("重启支付宝", "$bin 执行超时，继续尝试下一种方式")
                    continue
                }
                val code = p.exitValue()
                Log.i("重启支付宝", "$bin 执行结束 exit=$code")
                if (code == 0) return true
            } catch (t: Throwable) {
                Log.i("重启支付宝", "$bin 执行失败：${t.message}")
            }
        }
        return false
    }

    /** 无 root 兜底：发 restart 让宿主整体重载，再把支付宝拉到前台。 */
    private fun reloadWithoutRoot(app: Context): Boolean {
        try {
            if (!HostBridge.send(app, "restart", null, null, false)) {
                Log.i("重启支付宝", "模块重载广播未发出（未配对或宿主未运行）")
            }
        } catch (t: Throwable) {
            Log.i("重启支付宝", "发送模块重载广播失败：${t.message}")
        }
        try {
            Thread.sleep(600L)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
        return try {
            val launch = app.packageManager.getLaunchIntentForPackage(ALIPAY_PACKAGE)
                ?: Intent().setClassName(ALIPAY_PACKAGE, "com.eg.android.AlipayGphone.AlipayLogin")
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            app.startActivity(launch)
            Log.i("重启支付宝", "已发送模块重载广播并拉起支付宝")
            true
        } catch (t: Throwable) {
            Log.i("重启支付宝", "拉起支付宝失败：${t.message}")
            false
        }
    }
}
