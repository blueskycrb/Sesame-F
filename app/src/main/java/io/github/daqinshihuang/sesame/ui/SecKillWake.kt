package io.github.daqinshihuang.sesame.ui

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.util.Calendar

/**
 * 整点秒杀的「闹钟版」兜底：模块 App 用自己的精确闹钟在整点前把自己叫醒，
 * 再把宿主（支付宝）拉到前台，让宿主进程内的毫秒连打有机会执行。
 *
 * <p>为什么不直接用 AlarmManager 触发兑换：兑换要发宿主进程里的 RPC，模块 App 进程发不了，
 * 所以在宿主已被杀的情况下只能先把宿主拉起来，之后的到点执行由宿主自己的定时任务完成。
 */
object SecKillWake {

    private const val ACTION = "io.github.daqinshihuang.sesame.seckill.wake"
    const val HOST_PACKAGE = "com.eg.android.AlipayGphone"

    /** 提前量：宿主冷启动 + 配置加载通常要十几秒，留 30 秒 */
    private const val LEAD_MS = 30_000L
    private const val KEY_TIMES = "times"

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, SecKillWakeReceiver::class.java).setAction(ACTION)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            flags = flags or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getBroadcast(context, 1001, intent, flags)
    }

    /**
     * 按配置里的时间点（HH:mm[:ss]，逗号分隔）排下一次唤醒；无有效时间或已过则取消。
     */
    fun schedule(context: Context?, times: String?) {
        if (context == null) {
            return
        }
        val app = context.applicationContext
        val alarmManager = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = pendingIntent(app)
        alarmManager.cancel(pending)
        // 记下时间点：闹钟响过之后要靠它排下一次，不需要用户再进页面
        prefs(app).edit().putString(KEY_TIMES, times.orEmpty()).apply()
        val target = nextTarget(times) ?: return
        val at = target - LEAD_MS
        if (at <= System.currentTimeMillis()) {
            return
        }
        runCatching {
            if (useAlarmClock()) {
                // 闹钟式强唤醒：深睡下也几乎必定准点，代价是状态栏出现闹钟图标（默认关闭）
                alarmManager.setAlarmClock(
                    AlarmManager.AlarmClockInfo(at, showIntent(app)),
                    pending
                )
            } else if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                && !alarmManager.canScheduleExactAlarms()
            ) {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }
    }

    /** 秒杀强唤醒开关；读不到配置时按关闭处理，避免默认弹闹钟图标。 */
    private fun useAlarmClock(): Boolean = runCatching {
        io.github.daqinshihuang.sesame.data.AppConfig.load().seckillAlarmClock == true
    }.getOrDefault(false)

    /** 闹钟图标点击后打开的界面（AlarmClockInfo 必须带一个 showIntent）。 */
    private fun showIntent(context: Context): PendingIntent {
        val intent = Intent(context, io.github.daqinshihuang.sesame.ui.miuix.MiuixMainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        var flags = PendingIntent.FLAG_UPDATE_CURRENT
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            flags = flags or PendingIntent.FLAG_IMMUTABLE
        }
        return PendingIntent.getActivity(context, 1002, intent, flags)
    }

    /** 唤醒后按上次保存的时间点重排（次日同一时刻），闹钟只设一次也能天天生效。 */
    fun rescheduleSaved(context: Context?) {
        if (context == null) {
            return
        }
        schedule(context, prefs(context).getString(KEY_TIMES, null))
    }

    /**
     * 按当前配置重排唤醒闹钟：整点秒杀关闭时取消，开启时按「整点秒杀 | 时间点」排下一次。
     * <p>配置页保存后调用。原先只有扩展功能的会员兑换页会排闹钟，页面移除后改由配置页接手，
     * 否则冷启动一次都排不上，整点宿主没被拉起、秒杀任务根本不会执行。
     */
    fun rescheduleFromConfig(context: Context?) {
        if (context == null) {
            return
        }
        runCatching {
            val fields = io.github.daqinshihuang.sesame.data.ConfigV2.INSTANCE.getModelFields("antMember")
            val enabled = asBoolean(fields?.get("memberPointExchangeSecKill")?.value, false)
            // 10 点 / 20 点开关默认开启，与配置项的默认值保持一致
            val ten = asBoolean(fields?.get("memberSecKillAtTen")?.value, true)
            val twenty = asBoolean(fields?.get("memberSecKillAtTwenty")?.value, true)
            val custom = fields?.get("memberPointExchangeSecKillTimes")?.value?.toString().orEmpty()
            val times = io.github.daqinshihuang.sesame.model.task.antMember.MemberSecKillTimes
                .resolve(ten, twenty, custom)
            schedule(context, if (enabled) times else null)
        }
    }

    private fun asBoolean(value: Any?, def: Boolean): Boolean =
        value?.let { it == true || it.toString().equals("true", true) } ?: def

    private fun prefs(context: Context) =
        context.getSharedPreferences("sesame_f_seckill_wake", Context.MODE_PRIVATE)

    private fun nextTarget(times: String?): Long? {
        if (times.isNullOrBlank()) {
            return null
        }
        var best: Long? = null
        for (part in times.split(',', '，', ';', '；')) {
            val bits = part.trim().split(':')
            if (bits.size < 2) continue
            val h = bits[0].trim().toIntOrNull() ?: continue
            val m = bits[1].trim().toIntOrNull() ?: 0
            val s = bits.getOrNull(2)?.trim()?.toIntOrNull() ?: 0
            if (h !in 0..23 || m !in 0..59 || s !in 0..59) continue
            val c = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, h)
                set(Calendar.MINUTE, m)
                set(Calendar.SECOND, s)
                set(Calendar.MILLISECOND, 0)
            }
            var t = c.timeInMillis
            if (t <= System.currentTimeMillis()) {
                c.add(Calendar.DAY_OF_YEAR, 1)
                t = c.timeInMillis
            }
            if (best == null || t < best) {
                best = t
            }
        }
        return best
    }
}

/**
 * 闹钟落地：拉起宿主后直接收工（兑换由宿主进程的整点任务执行），并排好下一次。
 */
class SecKillWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        try {
            val launch = context.packageManager.getLaunchIntentForPackage(SecKillWake.HOST_PACKAGE)
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launch)
            }
        } catch (t: Throwable) {
            // 后台启动被系统拦截时只能放弃：宿主下次自然启动后由整点任务接管
        }
        // 唤醒一次即排下一次；配置改了会在打开会员兑换页时重排
        runCatching {
            SecKillWake.rescheduleSaved(context)
        }
    }
}
