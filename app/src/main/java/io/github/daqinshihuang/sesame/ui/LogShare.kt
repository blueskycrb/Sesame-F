package io.github.daqinshihuang.sesame.ui

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ClipData
import android.content.Intent
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.util.TypedValue
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.activity.ComponentActivity
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import io.github.daqinshihuang.sesame.ui.miuix.LogTab
import io.github.daqinshihuang.sesame.ui.miuix.forAccount
import io.github.daqinshihuang.sesame.ui.miuix.LogAccountNames
import io.github.daqinshihuang.sesame.util.CrashFingerprint
import io.github.daqinshihuang.sesame.util.FileUtil
import kotlinx.coroutines.*
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

internal fun showLogShare(activity: ComponentActivity, tab: LogTab, account: String?, names: LogAccountNames) {
    val dark = (activity.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
    val panelColor = if (dark) Color.rgb(24, 34, 48) else Color.WHITE
    val primaryColor = if (dark) Color.rgb(138, 180, 248) else Color.rgb(35, 102, 190)
    val textColor = if (dark) Color.WHITE else Color.rgb(28, 35, 48)
    val secondaryTextColor = if (dark) Color.rgb(176, 191, 210) else Color.rgb(80, 92, 112)
    val buttonColor = if (dark) Color.rgb(43, 58, 77) else Color.rgb(244, 246, 249)
    val selectedButtonColor = if (dark) Color.rgb(35, 75, 122) else Color.rgb(228, 240, 255)
    val now = LocalDateTime.now().withSecond(0).withNano(0)
    val times = arrayOf(now.minusMinutes(29), now)
    val day = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    val clock = DateTimeFormatter.ofPattern("HH:mm")
    val name = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
    val pad = (20 * activity.resources.displayMetrics.density).toInt()
    val density = activity.resources.displayMetrics.density
    val body = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(pad, pad / 3, pad, pad / 2)
        setBackgroundColor(panelColor)
    }
    val header = LinearLayout(activity).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
        setPadding(0, 0, 0, pad / 2)
    }
    header.addView(TextView(activity).apply {
        text = "分享 · ${tab.label}" + (account?.takeIf { it.isNotEmpty() }?.let { " · " + names.title(it) } ?: "")
        setTextColor(textColor)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 22f * density)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        includeFontPadding = false
    }, LinearLayout.LayoutParams(0, -2, 1f))
    val crashButton = TextView(activity).apply {
        text = "导出崩溃"
        setTextColor(primaryColor)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 14f * density)
        setTypeface(typeface, android.graphics.Typeface.BOLD)
        includeFontPadding = false
        setPadding(pad / 2, pad / 3, 0, pad / 3)
        isClickable = true
    }
    header.addView(crashButton, LinearLayout.LayoutParams(-2, -2))
    body.addView(header)
    fun section(text: String) = TextView(activity).apply {
        this.text = text
        setTextColor(secondaryTextColor)
        setTextSize(TypedValue.COMPLEX_UNIT_PX, 13f * activity.resources.displayMetrics.density)
        includeFontPadding = false
        setPadding(0, pad / 2, 0, pad / 4)
        body.addView(this)
    }
    fun style(button: Button, selected: Boolean = false) {
        button.isAllCaps = false
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, 14f * activity.resources.displayMetrics.density)
        button.includeFontPadding = false
        button.minHeight = (46 * activity.resources.displayMetrics.density).toInt()
        button.minimumHeight = button.minHeight
        button.stateListAnimator = null
        button.setTextColor(if (selected) primaryColor else textColor)
        button.background = GradientDrawable().apply {
            cornerRadius = pad / 2f
            setColor(if (selected) selectedButtonColor else buttonColor)
        }
        button.setPadding(pad / 3, 0, pad / 3, 0)
    }
    fun note(text: String) = TextView(activity).apply {
        this.text = text
        setTextColor(secondaryTextColor)
        setPadding(0, pad / 2, 0, pad / 4)
        body.addView(this)
    }
    val dates = Array(2) { Button(activity) }
    val hours = Array(2) { Button(activity) }
    fun refresh() {
        times.forEachIndexed { i, t ->
            dates[i].text = day.format(t)
            hours[i].text = clock.format(t)
        }
    }
    fun row(vararg buttons: Button): LinearLayout = LinearLayout(activity).apply {
        setPadding(0, pad / 8, 0, pad / 8)
        buttons.forEach { addView(it, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = pad / 4 }) }
        body.addView(this)
    }
    section("快捷范围")
    // 分享期间要禁用整排快捷按钮：这里必须持有这一行的引用，
    // 按 body 子项下标取会取到标题 TextView，转换失败直接闪退。
    val quickRow = row(*listOf("近30分钟", "近1小时", "今天").mapIndexed { index, label ->
        Button(activity).apply {
            text = label
            style(this, index == 0)
            setOnClickListener {
                val end = LocalDateTime.now().withSecond(0).withNano(0)
                times[1] = end
                times[0] = when (index) {
                    0 -> end.minusMinutes(29)
                    1 -> end.minusMinutes(59)
                    else -> end.toLocalDate().atStartOfDay()
                }
                refresh()
            }
        }
    }.toTypedArray())
    for (i in times.indices) {
        section(if (i == 0) "开始时间" else "结束时间（包含该分钟）")
        row(dates[i], hours[i])
        style(dates[i]); style(hours[i])
        dates[i].setOnClickListener {
            val t = times[i]
            DatePickerDialog(activity, { _, y, m, d ->
                times[i] = java.time.LocalDate.of(y, m + 1, d).atTime(t.toLocalTime())
                refresh()
            }, t.year, t.monthValue - 1, t.dayOfMonth).show()
        }
        hours[i].setOnClickListener {
            val t = times[i]
            TimePickerDialog(activity, { _, h, m ->
                times[i] = t.withHour(h).withMinute(m)
                refresh()
            }, t.hour, t.minute, true).show()
        }
    }
    refresh()
    val hint = note("按时间筛选当前分类的原始日志，不受搜索和显示条数限制。分享前请留意账号等隐私信息。")
    val dialog = AlertDialog.Builder(activity)
        .setView(ScrollView(activity).apply { addView(body) })
        .setNeutralButton("最新整份", null).setNegativeButton("取消", null)
        .setPositiveButton("分享时段", null).show()
    dialog.window?.let { window ->
        window.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = 24f * activity.resources.displayMetrics.density
            setColor(panelColor)
        })
        window.setDimAmount(.58f)
        window.setLayout((activity.resources.displayMetrics.widthPixels * .92f).toInt(), -2)
    }
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(primaryColor)
    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(textColor)
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(primaryColor)
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isAllCaps = false
    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).isAllCaps = false
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).isAllCaps = false
    var job: Job? = null
    dialog.setOnDismissListener { job?.cancel() }
    fun share(latest: Boolean) {
        if (job?.isActive == true) return
        val (from, end) = times
        if (!latest && from > end) {
            hint.text = "结束时间不能早于开始时间"
            return
        }
        hint.text = "正在整理日志…"
        for (i in 0..1) { dates[i].isEnabled = false; hours[i].isEnabled = false }
        for (i in 0 until quickRow.childCount) quickRow.getChildAt(i).isEnabled = false
        job = activity.lifecycleScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    val files = tab.types.flatMap { it.forAccount(account) }.filter { it.isFile && it.length() > 0 }
                    val newest = files.maxByOrNull { it.lastModified() } ?: return@withContext null
                    val dir = File(activity.cacheDir, "shared_logs").apply { mkdirs() }
                    dir.listFiles()?.filter { it.isFile && it.lastModified() < System.currentTimeMillis() - 86_400_000L }?.forEach { it.delete() }
                    val prefix = if (latest) newest.nameWithoutExtension else
                        tab.label + "-" + name.format(from) + "_" + name.format(end)
                    val target = File.createTempFile(prefix + "-", ".log", dir)
                    try {
                        if (latest) newest.copyTo(target, overwrite = true)
                        else if (target.bufferedWriter().use { LogRange.write(files, from, end.plusMinutes(1), it) } == 0) {
                            target.delete()
                            return@withContext null
                        }
                        ensureActive()
                        target
                    } catch (e: Exception) {
                        target.delete()
                        throw e
                    }
                }
                if (file == null) {
                    hint.text = if (latest) "暂无可分享的日志" else "该时段没有可识别的日志，请调整时间"
                    return@launch
                }
                val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", file)
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, file.name)
                    clipData = ClipData.newRawUri(file.name, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                activity.startActivity(Intent.createChooser(send, "分享日志"))
                dialog.dismiss()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                hint.text = "分享失败，请检查文件权限和可用空间"
            } finally {
                for (i in 0..1) { dates[i].isEnabled = true; hours[i].isEnabled = true }
                for (i in 0 until quickRow.childCount) quickRow.getChildAt(i).isEnabled = true
            }
        }
    }
    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { share(false) }
    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener { share(true) }
    crashButton.setOnClickListener { shareCrashBundle(activity, crashButton, hint, dialog) }
}

/** 崩溃诊断相关文件前缀；这些文件不进日志分类，只能从这里整包导出。 */
private val CRASH_PREFIXES = listOf("crash", "hook_error", "anr", "memory", "stability", "metrics")

/**
 * 导出一份崩溃诊断 zip：崩溃堆栈（含机型/系统/支付宝版本/最后执行模块）、Hook 异常、
 * 主线程阻塞与低内存记录。用户反馈闪退时直接把这个包发出来即可。
 */
private fun shareCrashBundle(activity: ComponentActivity, button: TextView, hint: TextView, dialog: AlertDialog) {
    if (!button.isEnabled) return
    button.isEnabled = false
    hint.text = "正在打包崩溃诊断…"
    activity.lifecycleScope.launch {
        var ok = false
        try {
            val file = withContext(Dispatchers.IO) { buildCrashBundle(activity) }
            if (file == null) {
                hint.text = "暂未发现崩溃或异常记录，无需导出"
                return@launch
            }
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.name)
                clipData = ClipData.newRawUri(file.name, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activity.startActivity(Intent.createChooser(send, "分享崩溃诊断"))
            ok = true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            hint.text = "导出失败，请检查可用空间"
        } finally {
            button.isEnabled = true
            if (ok) dialog.dismiss()
        }
    }
}

private fun buildCrashBundle(activity: ComponentActivity): File? {
    val dir = FileUtil.LOG_DIRECTORY_FILE ?: return null
    val files = dir.listFiles()
        ?.filter { it.isFile && it.length() > 0 && CRASH_PREFIXES.any { p -> it.name.startsWith("$p.") } }
        .orEmpty()
        .sortedBy { it.name }
    if (files.isEmpty()) return null
    val outDir = File(activity.cacheDir, "shared_logs").apply { mkdirs() }
    outDir.listFiles()
        ?.filter { it.isFile && it.lastModified() < System.currentTimeMillis() - 86_400_000L }
        ?.forEach { it.delete() }
    val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm").format(LocalDateTime.now())
    val target = File.createTempFile("崩溃诊断-$stamp-", ".zip", outDir)
    try {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            // 条目名用 ASCII：中文名在部分解压工具里会显示成乱码
            zip.putNextEntry(ZipEntry("README.txt"))
            zip.write((CrashFingerprint.capture() + "\n导出时间: " + LocalDateTime.now() + "\n").toByteArray())
            zip.closeEntry()
            files.forEach { source ->
                zip.putNextEntry(ZipEntry(source.name))
                source.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        return target
    } catch (e: Exception) {
        target.delete()
        throw e
    }
}
