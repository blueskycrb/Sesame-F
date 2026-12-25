package io.github.daqinshihuang.sesame.ui.theme

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import io.github.daqinshihuang.sesame.BuildConfig
import io.github.daqinshihuang.sesame.ui.settings.ThemePackagePolicy
import io.github.daqinshihuang.sesame.ui.settings.ThemeTempPolicy
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** 已解压校验、等待确认覆盖的导入结果；commit 或 discard 二选一 */
class PreparedThemeImport internal constructor(
    val theme: ThemePackage,
    internal val tempDir: File,
    val replacesExisting: Boolean
) {
    internal var consumed = false
}

/**
 * 主题包存储：应用私有目录、zip 安全解压导入、导出与删除。
 * 主题目录固定在 filesDir/app_themes/<id>/，不占 APK 体积、不需要存储权限。
 */
object ThemeStore {
    private const val THEMES_DIR_NAME = "app_themes"
    private const val THEME_JSON_NAME = "theme.json"
    private const val MAX_ENTRIES = 16
    private const val MAX_JSON_BYTES = 512L * 1024
    private const val MAX_IMAGE_BYTES = 8L * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 30L * 1024 * 1024
    private const val MAX_IMAGE_DIMENSION = 4096
    private const val MAX_IMAGE_PIXELS = 12L * 1024 * 1024
    private val ID_REGEX = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,39}$")

    fun themesDir(context: Context): File = File(context.applicationContext.filesDir, THEMES_DIR_NAME)

    fun listInstalled(
        context: Context,
        appVersion: String = BuildConfig.VERSION_NAME
    ): List<ThemePackage> {
        val root = themesDir(context)
        val entries = root.listFiles() ?: return emptyList()
        cleanupStaleTempDirs(entries)
        val dirs = entries.filter { it.isDirectory && !it.name.startsWith(".") }
        return dirs.mapNotNull { dir ->
            try {
                parseThemeDir(dir, appVersion)
            } catch (t: Throwable) {
                null
            }
        }.sortedWith(compareBy({ it.name.lowercase(Locale.ROOT) }, { it.id }))
    }

    fun readInstalled(
        context: Context,
        id: String,
        appVersion: String = BuildConfig.VERSION_NAME
    ): ThemePackage? {
        if (!ID_REGEX.matches(id) || isBuiltInThemeId(id)) return null
        val dir = File(themesDir(context), id)
        if (!dir.isDirectory) return null
        return try {
            parseThemeDir(dir, appVersion)
        } catch (t: Throwable) {
            null
        }
    }

    fun prepareImport(
        context: Context,
        uri: Uri,
        appVersion: String = BuildConfig.VERSION_NAME
    ): PreparedThemeImport = prepareImportInternal(context, appVersion) { tempDir ->
        context.contentResolver.openInputStream(uri)?.use { raw ->
            extractZip(raw, tempDir)
        } ?: throw ThemeImportException("无法读取所选文件")
    }

    /** 从本地文件导入（在线主题下载到私有缓存后使用），与 Uri 导入共用同一套校验与覆盖流程。 */
    fun prepareImport(
        context: Context,
        file: File,
        appVersion: String = BuildConfig.VERSION_NAME
    ): PreparedThemeImport = prepareImportInternal(context, appVersion) { tempDir ->
        if (!file.isFile) throw ThemeImportException("主题包文件不存在")
        file.inputStream().use { raw ->
            extractZip(raw, tempDir)
        }
    }

    private fun prepareImportInternal(
        context: Context,
        appVersion: String,
        fillZip: (File) -> Unit
    ): PreparedThemeImport {
        val root = themesDir(context)
        if (!root.exists() && !root.mkdirs()) throw ThemeImportException("无法创建主题目录")
        val tempDir = File(root, ".tmp-${UUID.randomUUID()}")
        if (!tempDir.mkdirs()) throw ThemeImportException("无法创建临时目录")
        activeTempPaths.add(tempDir.absolutePath)
        try {
            fillZip(tempDir)

            val jsonFile = File(tempDir, THEME_JSON_NAME)
            if (!jsonFile.isFile) throw ThemeImportException("主题包缺少 theme.json")

            val parsed = ThemeParser.parse(jsonFile.readText(Charsets.UTF_8), appVersion)
            var previewName = parsed.preview
            if (previewName == null) {
                val autoPreview = tempDir.listFiles()
                    ?.sortedBy { it.name.lowercase(Locale.ROOT) }
                    ?.firstOrNull {
                        it.isFile && it.name.startsWith("preview.", ignoreCase = true) &&
                            ThemeParser.isSafeAssetName(it.name)
                    }
                if (autoPreview != null) previewName = autoPreview.name
            }
            val withPreview = parsed.copy(preview = previewName)

            val referenced = listOfNotNull(
                withPreview.backgroundLight,
                withPreview.backgroundDark,
                withPreview.preview
            ).distinct()
            val frameworkAssets = listOf("crystal_shield", "crystal_suitcase", "crystal_banner")
                .flatMap { base -> listOf("$base.webp", "$base.png", "$base.jpg", "$base.jpeg") }
                .filter { File(tempDir, it).isFile }
            for (name in referenced) {
                if (!File(tempDir, name).isFile) throw ThemeImportException("主题包缺少引用的文件：$name")
            }
            for (name in referenced) validateImage(File(tempDir, name), "主题图片")
            for (name in frameworkAssets) validateImage(File(tempDir, name), "主题插画")

            val allFiles = tempDir.listFiles()?.filter { it.isFile }.orEmpty()
            val allowedExtra = (referenced + frameworkAssets).toSet()
            val unreferenced = allFiles.firstOrNull { it.name != THEME_JSON_NAME && it.name !in allowedExtra }
            if (unreferenced != null) {
                throw ThemeImportException("主题包包含未引用的文件：${unreferenced.name}")
            }

            val theme = withPreview.copy(dirPath = tempDir.absolutePath)
            val replaces = File(root, theme.id).exists()
            return PreparedThemeImport(theme, tempDir, replaces)
        } catch (t: Throwable) {
            activeTempPaths.remove(tempDir.absolutePath)
            tempDir.deleteRecursively()
            if (t is ThemeImportException) throw t
            throw ThemeImportException("主题包读取失败：${t.message ?: t.javaClass.simpleName}")
        }
    }

    /** 提交替换与删除互斥：主题页与在线主题页可能同时对同一 id 操作，交叉 rename 会让备份回滚错位 */
    private val storeLock = Any()

    fun commitImport(context: Context, prepared: PreparedThemeImport): ThemePackage = synchronized(storeLock) {
        if (prepared.consumed) throw ThemeImportException("该导入已处理")
        prepared.consumed = true
        val root = themesDir(context)
        if (!root.exists()) root.mkdirs()
        val finalDir = File(root, prepared.theme.id)
        val backupDir = File(root, ".old-${UUID.randomUUID()}")
        var movedOld = false
        try {
            if (finalDir.exists()) {
                if (!finalDir.renameTo(backupDir)) throw ThemeImportException("替换旧主题失败")
                movedOld = true
            }
            if (!prepared.tempDir.renameTo(finalDir)) {
                if (movedOld) backupDir.renameTo(finalDir)
                throw ThemeImportException("保存主题失败")
            }
            if (movedOld) backupDir.deleteRecursively()
            // 覆盖同 id 时清掉旧解析缓存：新 theme.json 若恰好同大小同 mtime，缓存会继续命中旧主题
            themeCache.remove(finalDir.absolutePath)
            activeTempPaths.remove(prepared.tempDir.absolutePath)
            return prepared.theme.copy(dirPath = finalDir.absolutePath)
        } catch (t: Throwable) {
            activeTempPaths.remove(prepared.tempDir.absolutePath)
            prepared.tempDir.deleteRecursively()
            if (movedOld && !finalDir.exists() && backupDir.exists()) backupDir.renameTo(finalDir)
            if (t is ThemeImportException) throw t
            throw ThemeImportException("保存主题失败：${t.message ?: t.javaClass.simpleName}")
        }
    }

    fun discardImport(prepared: PreparedThemeImport) {
        if (prepared.consumed) return
        prepared.consumed = true
        activeTempPaths.remove(prepared.tempDir.absolutePath)
        prepared.tempDir.deleteRecursively()
    }

    /** 清理进程被杀/异常中断后残留的 .tmp-/.old- 目录；仍在导入中的跳过 */
    private fun cleanupStaleTempDirs(entries: Array<out File>) {
        val now = System.currentTimeMillis()
        for (entry in entries) {
            if (!entry.isDirectory) continue
            if (!ThemeTempPolicy.shouldDelete(entry.name, entry.lastModified(), now, activeTempPaths.contains(entry.absolutePath))) continue
            entry.deleteRecursively()
        }
    }

    fun deleteInstalled(context: Context, id: String): Boolean = synchronized(storeLock) {
        if (!ID_REGEX.matches(id) || isBuiltInThemeId(id)) return false
        val dir = File(themesDir(context), id)
        if (!dir.exists()) return false
        dir.deleteRecursively()
        themeCache.remove(dir.absolutePath)
        // deleteRecursively 遇到个别文件失败会返回 false，但目录可能已被部分删除；
        // 以「目录是否真的消失」为准，避免上层当成成功、下次列表里又出现半个主题。
        !dir.exists()
    }

    private fun parseThemeDir(dir: File, appVersion: String): ThemePackage? {
        val jsonFile = File(dir, THEME_JSON_NAME)
        if (!jsonFile.isFile) return null
        if (jsonFile.length() > MAX_JSON_BYTES) return null
        val stamp = jsonFile.lastModified()
        val size = jsonFile.length()
        val cached = themeCache[dir.absolutePath]
        if (cached != null && cached.stamp == stamp && cached.size == size && cached.appVersion == appVersion) {
            return cached.pkg
        }
        val parsed = ThemeParser.parse(jsonFile.readText(Charsets.UTF_8), appVersion)
        if (parsed.id != dir.name) return null
        val pkg = parsed.copy(dirPath = dir.absolutePath)
        if (themeCache.size > 48) {
            themeCache.entries.minByOrNull { it.value.stamp }?.let { themeCache.remove(it.key) }
        }
        themeCache[dir.absolutePath] = CachedTheme(stamp, size, appVersion, pkg)
        return pkg
    }

    /**
     * 主题解析缓存：theme.json 的修改时间与大小都没变就复用上次解析结果。
     * <p>每个页面创建都会调用 {@link ThemePrefs#ensureLoaded}，没有缓存时会把已安装主题的
     * JSON 全部重读重解析一遍（每个可达 512KB），页面切换会因此掉帧。
     */
    private data class CachedTheme(
        val stamp: Long,
        val size: Long,
        val appVersion: String,
        val pkg: ThemePackage
    )

    private val themeCache = java.util.concurrent.ConcurrentHashMap<String, CachedTheme>()

    /** 正在导入/替换中的临时目录路径，清理残留时跳过 */
    private val activeTempPaths: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private fun extractZip(input: InputStream, tempDir: File) {
        val seenNames = HashSet<String>()
        var entries = 0
        var totalBytes = 0L
        var sawThemeJson = false
        val zip = ZipInputStream(BufferedInputStream(input, 16 * 1024))
        try {
            while (true) {
                val entry = zip.nextEntry ?: break
                entries++
                if (entries > MAX_ENTRIES) throw ThemeImportException("主题包文件数量过多（上限 $MAX_ENTRIES 个）")
                val name = entry.name
                if (entry.isDirectory || name.endsWith("/")) {
                    if (!ThemePackagePolicy.isValidZipEntryPath(name)) {
                        throw ThemeImportException("主题包包含非法目录：$name")
                    }
                    zip.closeEntry()
                    continue
                }
                if (!ThemePackagePolicy.isValidZipEntryPath(name)) {
                    throw ThemeImportException("主题包包含非法路径：$name")
                }
                if (name != THEME_JSON_NAME && !ThemeParser.isSafeAssetName(name)) {
                    throw ThemeImportException("主题包包含不允许的文件：$name")
                }
                if (!seenNames.add(name)) throw ThemeImportException("主题包存在重名文件：$name")
                if (name == THEME_JSON_NAME) sawThemeJson = true
                val perFileLimit = if (name == THEME_JSON_NAME) MAX_JSON_BYTES else MAX_IMAGE_BYTES
                val target = File(tempDir, name)
                totalBytes = copyWithLimit(zip, target, perFileLimit, totalBytes)
                zip.closeEntry()
            }
        } finally {
            runCatching { zip.close() }
        }
        if (!sawThemeJson) throw ThemeImportException("主题包缺少 theme.json")
    }

    private fun copyWithLimit(
        input: InputStream,
        target: File,
        perFileLimit: Long,
        totalUsed: Long
    ): Long {
        var total = totalUsed
        var written = 0L
        target.outputStream().buffered().use { out ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                written += read
                if (written > perFileLimit) {
                    throw ThemeImportException("${target.name} 超过大小上限（${perFileLimit / 1024}KB）")
                }
                total += read
                if (total > MAX_TOTAL_UNCOMPRESSED_BYTES) {
                    throw ThemeImportException("主题包解压后总大小超过上限（${MAX_TOTAL_UNCOMPRESSED_BYTES / 1024 / 1024}MB）")
                }
                out.write(buffer, 0, read)
            }
        }
        return total
    }

    /**
     * 将已安装的第三方主题重新打包为 .sftheme 输出流，供主题页「导出」按钮使用。
     * 只导出 theme.json 与主题实际引用的资源，不包含临时目录或其它多余文件。
     */
    fun exportInstalled(context: Context, id: String, output: OutputStream): Boolean {
        if (!ID_REGEX.matches(id) || isBuiltInThemeId(id)) return false
        val dir = File(themesDir(context), id)
        if (!dir.isDirectory || !dir.absoluteFile.equals(dir.canonicalFile)) return false
        val pkg = try {
            parseThemeDir(dir, BuildConfig.VERSION_NAME)
        } catch (t: Throwable) {
            null
        } ?: return false
        val jsonBytes = runCatching { ThemeParser.toJson(pkg).toByteArray(Charsets.UTF_8) }
            .getOrElse { return false }
        val referenced = listOfNotNull(
            pkg.backgroundLight, pkg.backgroundDark, pkg.preview
        ).distinct()
        val frameworkAssets = listOf("crystal_shield", "crystal_suitcase", "crystal_banner")
            .flatMap { base -> listOf("$base.webp", "$base.png", "$base.jpg", "$base.jpeg") }
            .filter { File(dir, it).isFile }
        val assetNames = (referenced + frameworkAssets).distinct().filter { name ->
            ThemeParser.isSafeAssetName(name) && File(dir, name).isFile
        }
        val files = LinkedHashMap<String, File>()
        files[THEME_JSON_NAME] = File(dir, THEME_JSON_NAME)
        for (name in assetNames) files[name] = File(dir, name)
        val zip = ZipOutputStream(BufferedOutputStream(output, 16 * 1024))
        var totalBytes = 0L
        return try {
            for ((name, file) in files) {
                val bytes = if (name == THEME_JSON_NAME) jsonBytes else file.readBytes()
                totalBytes += bytes.size
                if (totalBytes > MAX_TOTAL_UNCOMPRESSED_BYTES) return false
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            zip.flush()
            true
        } catch (t: Throwable) {
            false
        } finally {
            runCatching { zip.close() }
        }
    }

    private fun validateImage(file: File, label: String) {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            BitmapFactory.decodeFile(file.absolutePath, opts)
        } catch (t: Throwable) {
            throw ThemeImportException("$label 无法解码")
        }
        val width = opts.outWidth
        val height = opts.outHeight
        if (width <= 0 || height <= 0) throw ThemeImportException("$label 不是有效图片")
        if (width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION ||
            width.toLong() * height.toLong() > MAX_IMAGE_PIXELS
        ) {
            throw ThemeImportException("$label 尺寸过大（上限 4096×4096 且不超过 1200 万像素）")
        }
    }
}
