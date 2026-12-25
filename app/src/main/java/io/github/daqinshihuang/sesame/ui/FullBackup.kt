package io.github.daqinshihuang.sesame.ui

import android.content.Context
import android.os.Environment
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * 全量备份：把配置目录整包打包（全部账号配置、全局设置、各类 ID 映射），
 * 卸载重装后可一键恢复，不必逐个账号重新配。
 *
 * <p>备份落在公共下载目录（`Download/sesame-full-backup-*.zip`）：
 * 卸载模块 App 不会清掉这里，重装后仍能找回。日志、旧备份目录（log/bak）不打包。
 */
object FullBackup {

    private const val PREFIX = "sesame-full-backup-"
    private const val KEY = "sesame_f_full_backup"

    /** 公共下载目录；拿不到时退回 App 外部私有目录。 */
    private fun targetDir(context: Context): File {
        val dir = try {
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        } catch (t: Throwable) {
            null
        }
        if (dir != null && (dir.exists() || dir.mkdirs())) {
            return dir
        }
        val fallback = File(context.getExternalFilesDir(null), "backup")
        fallback.mkdirs()
        return fallback
    }

    /** 打包全部配置；返回生成的 zip，失败返回 null。 */
    fun backup(context: Context): File? {
        val root = io.github.daqinshihuang.sesame.util.FileUtil.MAIN_DIRECTORY_FILE ?: return null
        if (!root.exists()) {
            return null
        }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
        val zip = File(targetDir(context), "$PREFIX$stamp.zip")
        var count = 0
        try {
            ZipOutputStream(FileOutputStream(zip)).use { out ->
                root.walkTopDown().forEach { f ->
                    if (!f.isFile || f.length() <= 0) return@forEach
                    val rel = f.absolutePath.removePrefix(root.absolutePath).trimStart('/')
                    if (rel.startsWith("log/") || rel.startsWith("bak/") || rel.contains("/log/")) return@forEach
                    out.putNextEntry(ZipEntry(rel))
                    FileInputStream(f).use { it.copyTo(out) }
                    out.closeEntry()
                    count++
                }
            }
            if (count == 0) {
                zip.delete()
                return null
            }
            rememberPath(context, zip.absolutePath)
            return zip
        } catch (t: Throwable) {
            zip.delete()
            return null
        }
    }

    /** 最近一次备份（优先上次记录，找不到就按名字取最新的）。 */
    fun latestBackup(context: Context): File? {
        val remembered = context.getSharedPreferences(KEY, Context.MODE_PRIVATE)
            .getString("last", null)?.let { File(it) }
        if (remembered != null && remembered.exists() && remembered.length() > 0) {
            return remembered
        }
        val list = targetDir(context).listFiles { f -> f.name.startsWith(PREFIX) && f.name.endsWith(".zip") }
            ?: return null
        return list.maxByOrNull { it.lastModified() }
    }

    /** 把备份解回配置目录，返回恢复的文件数；调用方随后应推配置并重启宿主。 */
    fun restore(context: Context, zip: File): Int {
        val root = io.github.daqinshihuang.sesame.util.FileUtil.MAIN_DIRECTORY_FILE ?: return 0
        var count = 0
        try {
            ZipInputStream(FileInputStream(zip)).use { input ->
                var entry: ZipEntry? = input.nextEntry
                while (entry != null) {
                    val rel = entry.name
                    if (!entry.isDirectory && rel.isNotEmpty() && !rel.contains("..")) {
                        val out = File(root, rel)
                        out.parentFile?.mkdirs()
                        FileOutputStream(out).use { input.copyTo(it) }
                        count++
                    }
                    input.closeEntry()
                    entry = input.nextEntry
                }
            }
        } catch (t: Throwable) {
            return 0
        }
        return count
    }

    private fun rememberPath(context: Context, path: String) {
        context.getSharedPreferences(KEY, Context.MODE_PRIVATE)
            .edit().putString("last", path).apply()
    }
}
