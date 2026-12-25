package io.github.daqinshihuang.sesame.ui.theme.online

import android.content.Context
import io.github.daqinshihuang.sesame.BuildConfig
import io.github.daqinshihuang.sesame.ui.settings.ThemeOnlinePolicy
import io.github.daqinshihuang.sesame.ui.theme.ThemeImportException
import io.github.daqinshihuang.sesame.ui.theme.ThemePackage
import io.github.daqinshihuang.sesame.ui.theme.ThemeParser
import io.github.daqinshihuang.sesame.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipFile

/**
 * 在线主题仓库：官方示例索引、订阅解析、预览缓存与安装包下载。
 * 主题元数据只通过 HTTP Range 读取远程 zip 中的 theme.json；完整包仅在安装时下载。
 */
object ThemeOnlineRepository {
    const val OFFICIAL_OWNER = "Daqinshihuang"
    const val OFFICIAL_REPO = "Sesame-F"
    const val OFFICIAL_BRANCH = "main"
    const val OFFICIAL_SAMPLES_PATH = "docs/samples"
    const val REFRESH_INTERVAL_MS = 10L * 60 * 1000

    private const val API_BASE = "https://api.github.com"
    private const val RAW_BASE = "https://raw.githubusercontent.com"
    private const val MAX_INDEX_BYTES = 512L * 1024
    private const val MAX_TREE_BYTES = 4L * 1024 * 1024
    private const val MAX_TEXT_BYTES = 512L * 1024
    private const val MAX_THEME_JSON_BYTES = 512L * 1024
    private const val MAX_ASSET_BYTES = 8L * 1024 * 1024
    private const val MAX_PACKAGE_BYTES = 32L * 1024 * 1024
    private const val MAX_REPO_THEMES = 200
    private const val MAX_TEXT_LINKS = 200

    data class CacheSnapshot(
        val savedAt: Long,
        val official: List<ThemeOnlineEntry>,
        val sources: List<SubscriptionSource>
    )

    data class SubscriptionUiInfo(
        val kind: SubscriptionKind?,
        val label: String,
        val owner: String?
    )

    private val defaultBranchCache = ConcurrentHashMap<String, String>()

    // ---------- 缓存 ----------

    fun loadCache(context: Context): CacheSnapshot? {
        val json = ThemeOnlinePrefs(context).readCacheJson() ?: return null
        return runCatching {
            val root = JSONObject(json)
            val official = root.optJSONArray("official")?.let { array ->
                (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::entryFromJson) }
            }.orEmpty()
            val sources = root.optJSONArray("sources")?.let { array ->
                (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::sourceFromJson) }
            }.orEmpty()
            CacheSnapshot(root.optLong("savedAt", 0L), official, sources)
        }.getOrNull()
    }

    fun saveCache(context: Context, snapshot: CacheSnapshot) {
        runCatching {
            val root = JSONObject()
            root.put("savedAt", snapshot.savedAt)
            root.put("official", JSONArray().apply { snapshot.official.forEach { put(entryToJson(it)) } })
            root.put("sources", JSONArray().apply { snapshot.sources.forEach { put(sourceToJson(it)) } })
            ThemeOnlinePrefs(context).writeCacheJson(root.toString())
        }
    }

    private fun entryToJson(e: ThemeOnlineEntry): JSONObject = JSONObject().apply {
        put("fileUrl", e.fileUrl)
        put("originKind", e.originKind.name)
        e.owner?.let { put("owner", it) }
        e.repoPath?.let { put("repoPath", it) }
        put("fileName", e.fileName)
        put("size", e.size)
        e.sha?.let { put("sha", it) }
        e.themeJson?.let { put("themeJson", it) }
        put("themeId", e.themeId)
        put("themeTitle", e.themeTitle)
        put("author", e.author)
        put("version", e.version)
        put("description", e.description)
        e.minAppVersion?.let { put("minAppVersion", it) }
        e.parseError?.let { put("parseError", it) }
    }

    private fun entryFromJson(obj: JSONObject): ThemeOnlineEntry? {
        val fileUrl = obj.optStringOrNull("fileUrl") ?: return null
        val kind = runCatching { ThemeOriginKind.valueOf(obj.optString("originKind")) }
            .getOrElse { ThemeOriginKind.DIRECT }
        return ThemeOnlineEntry(
            fileUrl = fileUrl,
            originKind = kind,
            owner = obj.optStringOrNull("owner"),
            repoPath = obj.optStringOrNull("repoPath"),
            fileName = obj.optString("fileName").ifBlank { fileNameFromUrl(fileUrl) },
            size = obj.optLong("size", 0L),
            sha = obj.optStringOrNull("sha"),
            themeJson = obj.optStringOrNull("themeJson"),
            themeId = obj.optString("themeId"),
            themeTitle = obj.optString("themeTitle"),
            author = obj.optString("author"),
            version = obj.optString("version"),
            description = obj.optString("description"),
            minAppVersion = obj.optStringOrNull("minAppVersion"),
            parseError = obj.optStringOrNull("parseError")
        )
    }

    private fun sourceToJson(s: SubscriptionSource): JSONObject = JSONObject().apply {
        put("url", s.url)
        put("kind", s.kind.name)
        put("label", s.label)
        s.owner?.let { put("owner", it) }
        s.repo?.let { put("repo", it) }
        put("ok", s.ok)
        s.error?.let { put("error", it) }
        put("linkCount", s.linkCount)
        put("innerFailed", s.innerFailed)
        put("updatedAt", s.updatedAt)
        put("entries", JSONArray().apply { s.entries.forEach { put(entryToJson(it)) } })
    }

    private fun sourceFromJson(obj: JSONObject): SubscriptionSource? {
        val url = obj.optStringOrNull("url") ?: return null
        val kind = runCatching { SubscriptionKind.valueOf(obj.optString("kind")) }
            .getOrElse { SubscriptionKind.TEXT }
        val entries = obj.optJSONArray("entries")?.let { array ->
            (0 until array.length()).mapNotNull { i -> array.optJSONObject(i)?.let(::entryFromJson) }
        }.orEmpty()
        return SubscriptionSource(
            url = url,
            kind = kind,
            label = obj.optString("label"),
            owner = obj.optStringOrNull("owner"),
            repo = obj.optStringOrNull("repo"),
            ok = obj.optBoolean("ok", true),
            error = obj.optStringOrNull("error"),
            linkCount = obj.optInt("linkCount", 0),
            innerFailed = obj.optInt("innerFailed", 0),
            entries = entries,
            updatedAt = obj.optLong("updatedAt", 0L)
        )
    }

    private fun JSONObject.optStringOrNull(key: String): String? =
        if (has(key) && !isNull(key)) optString(key) else null

    // ---------- 输入链接解析 ----------

    fun parseInputLink(raw: String): ParsedInputLink? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", true)) return null
        val host = uri.host?.lowercase() ?: return null
        val path = uri.path.orEmpty()
        val segments = path.split('/').filter { it.isNotBlank() }
        val lowerPath = path.lowercase(Locale.ROOT)
        if (host == "github.com" || host == "www.github.com") {
            if (segments.size >= 2) {
                val owner = segments[0]
                val repo = segments[1].removeSuffix(".git")
                if (owner.isNotBlank() && repo.isNotBlank()) {
                    val third = segments.getOrNull(2)?.lowercase(Locale.ROOT)
                    if (third == "tree" && segments.size >= 4) {
                        val branch = segments[3]
                        val subPath = segments.drop(4).joinToString("/")
                        return ParsedInputLink.Repo(owner, repo, branch, subPath)
                    }
                    if ((third == "blob" || third == "raw") && segments.size >= 5) {
                        val branch = segments[3]
                        val sub = segments.drop(4).joinToString("/")
                        val rawUrl = "$RAW_BASE/$owner/$repo/${encodePath(branch)}/${encodePath(sub)}"
                        // GitHub blob 页面本身是 HTML；转成 raw 后按内容处理：.sftheme 当主题包，其它当纯文本链接清单
                        return if (sub.lowercase(Locale.ROOT).endsWith(".sftheme")) {
                            ParsedInputLink.Direct(rawUrl)
                        } else {
                            ParsedInputLink.Text(rawUrl)
                        }
                    }
                    if (segments.size == 2) {
                        return ParsedInputLink.Repo(owner, repo)
                    }
                    if (lowerPath.endsWith(".sftheme")) {
                        return ParsedInputLink.Direct(trimmed)
                    }
                }
            }
            return null
        }
        if (lowerPath.endsWith(".sftheme")) return ParsedInputLink.Direct(trimmed)
        return ParsedInputLink.Text(trimmed)
    }

    fun describeInput(raw: String): SubscriptionUiInfo {
        val trimmed = raw.trim()
        return when (val link = parseInputLink(trimmed)) {
            is ParsedInputLink.Repo -> SubscriptionUiInfo(SubscriptionKind.REPO, link.owner, link.owner)
            is ParsedInputLink.Direct -> SubscriptionUiInfo(SubscriptionKind.DIRECT, displayDomain(trimmed), null)
            is ParsedInputLink.Text -> SubscriptionUiInfo(SubscriptionKind.TEXT, displayDomain(trimmed), null)
            null -> SubscriptionUiInfo(null, displayDomain(trimmed), null)
        }
    }

    // ---------- 刷新与解析 ----------

    suspend fun refreshAll(context: Context): CacheSnapshot = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        ThemeOnlineNetwork.init(app)
        val prefs = ThemeOnlinePrefs(app)
        val previous = loadCache(app)
        val lookup = ConcurrentHashMap<String, String>()
        fun seed(entry: ThemeOnlineEntry) {
            val key = cacheLookupKey(entry) ?: return
            val json = entry.themeJson ?: return
            lookup[key] = json
        }
        previous?.official?.forEach(::seed)
        previous?.sources?.forEach { source -> source.entries.forEach(::seed) }

        val official = fetchOfficial(app, lookup)
        val sources = prefs.subscriptionUrls().map { url ->
            resolveSubscription(app, url, lookup)
        }
        val snapshot = CacheSnapshot(System.currentTimeMillis(), official, sources)
        saveCache(app, snapshot)
        snapshot
    }

    private fun cacheLookupKey(entry: ThemeOnlineEntry): String? {
        val sha = entry.sha?.takeIf { it.isNotBlank() } ?: return null
        return "${entry.fileUrl}|$sha"
    }

    private suspend fun resolveSubscription(
        context: Context,
        rawUrl: String,
        lookup: ConcurrentHashMap<String, String>
    ): SubscriptionSource {
        val url = rawUrl.trim()
        val now = System.currentTimeMillis()
        val invalid = !url.startsWith("https://", ignoreCase = true)
        if (invalid) {
            val info = describeInput(url)
            return SubscriptionSource(
                url = url,
                kind = info.kind ?: SubscriptionKind.TEXT,
                label = info.label,
                owner = info.owner,
                ok = false,
                error = "仅支持 https 链接",
                updatedAt = now
            )
        }
        val link = parseInputLink(url)
        if (link == null) {
            val info = describeInput(url)
            return SubscriptionSource(
                url = url,
                kind = info.kind ?: SubscriptionKind.TEXT,
                label = info.label,
                owner = info.owner,
                ok = false,
                error = "不支持的链接，请使用 GitHub 仓库链接或 .sftheme 直链",
                updatedAt = now
            )
        }
        val kind = when (link) {
            is ParsedInputLink.Repo -> SubscriptionKind.REPO
            is ParsedInputLink.Direct -> SubscriptionKind.DIRECT
            is ParsedInputLink.Text -> SubscriptionKind.TEXT
        }
        return try {
            when (link) {
                is ParsedInputLink.Repo -> resolveRepo(context, url, link, lookup, now)
                is ParsedInputLink.Direct -> resolveDirect(context, url, link, lookup, now)
                is ParsedInputLink.Text -> resolveText(context, url, link, lookup, now)
            }
        } catch (t: Throwable) {
            SubscriptionSource(
                url = url,
                kind = kind,
                label = when (link) {
                    is ParsedInputLink.Repo -> link.owner
                    else -> displayDomain(url)
                },
                owner = (link as? ParsedInputLink.Repo)?.owner,
                repo = (link as? ParsedInputLink.Repo)?.repo,
                ok = false,
                error = t.message ?: "解析失败",
                updatedAt = now
            )
        }
    }

    private suspend fun fetchOfficial(
        context: Context,
        lookup: ConcurrentHashMap<String, String>
    ): List<ThemeOnlineEntry> {
        val api = "$API_BASE/repos/$OFFICIAL_OWNER/$OFFICIAL_REPO/contents/$OFFICIAL_SAMPLES_PATH"
        val text = try {
            ThemeOnlineNetwork.fetchText(api, MAX_INDEX_BYTES)
        } catch (t: Throwable) {
            throw ThemeOnlineException("官方示例获取失败：${t.message ?: "请检查网络后重试"}")
        }
        val array = try {
            JSONArray(text)
        } catch (t: Throwable) {
            throw ThemeOnlineException("官方示例索引解析失败")
        }
        val bases = ArrayList<ThemeOnlineEntry>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            if (item.optString("type") != "file") continue
            val name = item.optString("name")
            if (!name.endsWith(".sftheme", ignoreCase = true)) continue
            val rawUrl = item.optString("download_url").takeIf { it.isNotBlank() }
                ?: "$RAW_BASE/$OFFICIAL_OWNER/$OFFICIAL_REPO/$OFFICIAL_BRANCH/$OFFICIAL_SAMPLES_PATH/$name"
            bases.add(
                ThemeOnlineEntry(
                    fileUrl = rawUrl,
                    originKind = ThemeOriginKind.OFFICIAL,
                    owner = OFFICIAL_OWNER,
                    repoPath = "$OFFICIAL_OWNER/$OFFICIAL_REPO/$OFFICIAL_SAMPLES_PATH",
                    fileName = name,
                    size = item.optLong("size", 0L),
                    sha = item.optString("sha").takeIf { it.isNotBlank() }
                )
            )
        }
        if (bases.isEmpty()) throw ThemeOnlineException("官方示例目录没有 .sftheme 主题包")
        return fetchMetadataParallel(context, bases, lookup)
    }

    private suspend fun resolveRepo(
        context: Context,
        inputUrl: String,
        link: ParsedInputLink.Repo,
        lookup: ConcurrentHashMap<String, String>,
        now: Long
    ): SubscriptionSource {
        val owner = link.owner
        val repo = link.repo
        val branch = link.branch?.takeIf { it.isNotBlank() } ?: defaultBranch(owner, repo)
        val treeUrl = "$API_BASE/repos/$owner/$repo/git/trees/${encodePath(branch)}?recursive=1"
        val text = ThemeOnlineNetwork.fetchText(treeUrl, MAX_TREE_BYTES)
        val root = try {
            JSONObject(text)
        } catch (t: Throwable) {
            throw ThemeOnlineException("仓库目录解析失败")
        }
        val tree = root.optJSONArray("tree") ?: throw ThemeOnlineException("仓库目录为空")
        val subPath = link.subPath.trim('/')
        val bases = ArrayList<ThemeOnlineEntry>()
        for (i in 0 until tree.length()) {
            val item = tree.optJSONObject(i) ?: continue
            if (item.optString("type") != "blob") continue
            val path = item.optString("path")
            if (!path.endsWith(".sftheme", ignoreCase = true)) continue
            if (subPath.isNotEmpty() && path != subPath && !path.startsWith("$subPath/")) continue
            val rawUrl = "$RAW_BASE/$owner/$repo/${encodePath(branch)}/${encodePath(path)}"
            val fileName = path.substringAfterLast('/')
            val dirPath = path.substringBeforeLast('/', "")
            bases.add(
                ThemeOnlineEntry(
                    fileUrl = rawUrl,
                    originKind = ThemeOriginKind.REPO,
                    owner = owner,
                    repoPath = listOf(owner, repo, dirPath).filter { it.isNotBlank() }.joinToString("/"),
                    fileName = fileName,
                    size = item.optLong("size", 0L),
                    sha = item.optString("sha").takeIf { it.isNotBlank() }
                )
            )
            if (bases.size >= MAX_REPO_THEMES) break
        }
        val entries = fetchMetadataParallel(context, bases, lookup)
        return SubscriptionSource(
            url = inputUrl,
            kind = SubscriptionKind.REPO,
            label = owner,
            owner = owner,
            repo = repo,
            ok = true,
            entries = entries,
            updatedAt = now
        )
    }

    private suspend fun resolveDirect(
        context: Context,
        inputUrl: String,
        link: ParsedInputLink.Direct,
        lookup: ConcurrentHashMap<String, String>,
        now: Long
    ): SubscriptionSource {
        val base = ThemeOnlineEntry(
            fileUrl = link.url,
            originKind = ThemeOriginKind.DIRECT,
            fileName = fileNameFromUrl(link.url)
        )
        val resolved = withMetadata(context, base, lookup)
        if (resolved.themeJson == null && resolved.parseError != null) {
            return SubscriptionSource(
                url = inputUrl,
                kind = SubscriptionKind.DIRECT,
                label = displayDomain(inputUrl),
                ok = false,
                error = resolved.parseError ?: "无法读取主题信息",
                updatedAt = now
            )
        }
        return SubscriptionSource(
            url = inputUrl,
            kind = SubscriptionKind.DIRECT,
            label = displayDomain(inputUrl),
            ok = true,
            entries = listOf(resolved),
            updatedAt = now
        )
    }

    private suspend fun resolveText(
        context: Context,
        inputUrl: String,
        link: ParsedInputLink.Text,
        lookup: ConcurrentHashMap<String, String>,
        now: Long
    ): SubscriptionSource {
        val text = ThemeOnlineNetwork.fetchText(link.url, MAX_TEXT_BYTES)
        val lines = text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .filter { it.startsWith("https://", ignoreCase = true) }
            .toList()
        val limited = lines.take(MAX_TEXT_LINKS)
        if (limited.isEmpty()) {
            return SubscriptionSource(
                url = inputUrl,
                kind = SubscriptionKind.TEXT,
                label = displayDomain(inputUrl),
                ok = false,
                error = "文本中没有可用链接",
                updatedAt = now
            )
        }
        val entries = ArrayList<ThemeOnlineEntry>()
        var innerFailed = 0
        for (line in limited) {
            val inner = parseInputLink(line)
            if (inner == null || inner is ParsedInputLink.Text) {
                innerFailed++
                continue
            }
            try {
                when (inner) {
                    is ParsedInputLink.Repo -> {
                        val source = resolveRepo(context, line, inner, lookup, now)
                        if (source.ok) entries.addAll(source.entries) else innerFailed++
                    }
                    is ParsedInputLink.Direct -> {
                        val base = ThemeOnlineEntry(
                            fileUrl = inner.url,
                            originKind = ThemeOriginKind.DIRECT,
                            fileName = fileNameFromUrl(inner.url)
                        )
                        val resolved = withMetadata(context, base, lookup)
                        if (resolved.themeJson == null && resolved.parseError != null) {
                            innerFailed++
                        } else {
                            entries.add(resolved)
                        }
                    }
                    else -> innerFailed++
                }
            } catch (t: Throwable) {
                innerFailed++
                Log.i("ThemeOnline", "文本内链接解析失败: $line (${t.message})")
            }
        }
        return SubscriptionSource(
            url = inputUrl,
            kind = SubscriptionKind.TEXT,
            label = displayDomain(inputUrl),
            ok = true,
            linkCount = limited.size,
            innerFailed = innerFailed,
            entries = entries.distinctBy { it.fileUrl },
            updatedAt = now
        )
    }

    private suspend fun defaultBranch(owner: String, repo: String): String {
        val key = "$owner/$repo"
        defaultBranchCache[key]?.let { return it }
        val text = ThemeOnlineNetwork.fetchText("$API_BASE/repos/$owner/$repo", MAX_INDEX_BYTES)
        val branch = runCatching { JSONObject(text).optString("default_branch") }
            .getOrNull()
            ?.takeIf { it.isNotBlank() } ?: "main"
        defaultBranchCache[key] = branch
        return branch
    }

    private suspend fun fetchMetadataParallel(
        context: Context,
        bases: List<ThemeOnlineEntry>,
        lookup: ConcurrentHashMap<String, String>
    ): List<ThemeOnlineEntry> = coroutineScope {
        if (bases.isEmpty()) return@coroutineScope emptyList()
        val semaphore = Semaphore(4)
        bases.map { base ->
            async(Dispatchers.IO) {
                semaphore.withPermit { withMetadata(context, base, lookup) }
            }
        }.awaitAll()
    }

    private suspend fun withMetadata(
        context: Context,
        base: ThemeOnlineEntry,
        lookup: ConcurrentHashMap<String, String>
    ): ThemeOnlineEntry {
        val key = cacheLookupKey(base)
        val cached = key?.let { lookup[it] }
        val json = cached ?: try {
            val fetched = fetchThemeJson(context, base.fileUrl)
            if (key != null) lookup[key] = fetched
            fetched
        } catch (t: Throwable) {
            return base.copy(parseError = t.message ?: "无法读取主题信息")
        }
        return parseEntryJson(base, json)
    }

    private fun parseEntryJson(base: ThemeOnlineEntry, json: String): ThemeOnlineEntry {
        val obj = runCatching { JSONObject(json) }.getOrNull()
        val id = obj?.optString("id").orEmpty()
        val title = obj?.optString("name").orEmpty().ifBlank { base.fileName.removeSuffix(".sftheme") }
        val author = obj?.optString("author").orEmpty()
        val version = obj?.optString("version").orEmpty().ifBlank { "1.0" }
        val description = obj?.optString("description").orEmpty()
        val minApp = obj?.optString("minAppVersion")?.takeIf { it.isNotBlank() }
        return try {
            val pkg = ThemeParser.parse(json, BuildConfig.VERSION_NAME)
            base.copy(
                themeJson = json,
                themeId = pkg.id,
                themeTitle = pkg.name,
                author = pkg.author,
                version = pkg.version,
                description = pkg.description,
                minAppVersion = pkg.minAppVersion,
                parseError = null
            )
        } catch (t: Throwable) {
            base.copy(
                themeJson = json,
                themeId = id,
                themeTitle = title,
                author = author,
                version = version,
                description = description,
                minAppVersion = minApp,
                parseError = t.message ?: "主题信息解析失败"
            )
        }
    }

    // ---------- 远程 theme.json / 预览资源 ----------

    private suspend fun fetchThemeJson(context: Context, fileUrl: String): String {
        return try {
            val zip = RemoteZip.open(fileUrl)
            zip.readEntry("theme.json", MAX_THEME_JSON_BYTES).toString(Charsets.UTF_8)
        } catch (e: RangeUnsupportedException) {
            val full = downloadFullForPreview(context, fileUrl)
            readEntryFromZipFile(full, "theme.json", MAX_THEME_JSON_BYTES).toString(Charsets.UTF_8)
        }
    }

    fun themePackageForEntry(entry: ThemeOnlineEntry): ThemePackage? {
        if (entry.parseError != null) return null
        val json = entry.themeJson ?: return null
        return runCatching { ThemeParser.parse(json, BuildConfig.VERSION_NAME) }.getOrNull()
    }

    /**
     * 为预览页按需准备主题包：读取背景图/插画等预览资源到 cacheDir（不进入已安装主题目录）。
     * 读取失败时退回仅含 theme.json 的基础包，仍可实时渲染界面结构。
     */
    suspend fun preparePreviewPackage(context: Context, entry: ThemeOnlineEntry): ThemePackage? =
        withContext(Dispatchers.IO) {
            if (entry.parseError != null) return@withContext null
            val json = entry.themeJson ?: return@withContext null
            val parsed = runCatching { ThemeParser.parse(json, BuildConfig.VERSION_NAME) }.getOrNull()
                ?: return@withContext null
            val app = context.applicationContext
            val dir = previewDir(app, entry)
            val marker = File(dir, ".ready")
            if (!marker.isFile) {
                runCatching { loadPreviewAssets(app, entry, json, parsed, dir) }
                    .onFailure { Log.i("ThemeOnline", "预览资源加载失败: ${it.message}") }
            }
            if (marker.isFile) parsed.copy(dirPath = dir.absolutePath) else parsed
        }

    private fun previewDir(context: Context, entry: ThemeOnlineEntry): File {
        val key = "${entry.fileUrl}|${entry.sha.orEmpty()}|${entry.themeJson.hashCode()}"
        return File(context.cacheDir, "theme_online/preview/${sha1Hex(key)}")
    }

    private suspend fun loadPreviewAssets(
        context: Context,
        entry: ThemeOnlineEntry,
        json: String,
        pkg: ThemePackage,
        dir: File
    ) {
        dir.deleteRecursively()
        if (!dir.mkdirs()) throw ThemeOnlineException("无法创建预览缓存目录")
        try {
            File(dir, "theme.json").writeText(json, Charsets.UTF_8)
            val candidates = LinkedHashSet<String>()
            pkg.backgroundLight?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
            pkg.backgroundDark?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
            pkg.preview?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
            for (base in listOf("crystal_shield", "crystal_suitcase", "crystal_banner")) {
                for (ext in listOf("webp", "png", "jpg", "jpeg")) {
                    candidates.add("$base.$ext")
                }
            }
            var loadedFromZip = false
            try {
                val zip = RemoteZip.open(entry.fileUrl)
                loadedFromZip = true
                for (name in candidates) {
                    val info = zip.entries[name] ?: continue
                    if (info.uncompressedSize > MAX_ASSET_BYTES) continue
                    val bytes = runCatching { zip.readEntry(name, MAX_ASSET_BYTES) }.getOrNull() ?: continue
                    File(dir, name).writeBytes(bytes)
                }
                zip.close()
            } catch (e: RangeUnsupportedException) {
                loadedFromZip = false
            }
            if (!loadedFromZip) {
                val full = downloadFullForPreview(context, entry.fileUrl)
                ZipFile(full).use { zf ->
                    for (name in candidates) {
                        val ze = zf.getEntry(name) ?: continue
                        if (ze.isDirectory || ze.size > MAX_ASSET_BYTES) continue
                        val input = zf.getInputStream(ze)
                        val bytes = runCatching { readStreamLimited(input, MAX_ASSET_BYTES) }.getOrNull() ?: continue
                        File(dir, name).writeBytes(bytes)
                    }
                }
            }
            File(dir, ".ready").writeText("1")
        } catch (t: Throwable) {
            dir.deleteRecursively()
            throw t
        }
    }

    private suspend fun downloadFullForPreview(context: Context, fileUrl: String): File {
        val dir = File(context.cacheDir, "theme_online/full")
        val target = File(dir, "${sha1Hex(fileUrl)}.sftheme")
        pruneDownloadCache(dir, target.absolutePath)
        return ThemeOnlineNetwork.downloadToFile(fileUrl, target, MAX_PACKAGE_BYTES)
    }

    /** 清理下载缓存目录里过期的 .sftheme 与残留的 .part（当前目标文件跳过） */
    private fun pruneDownloadCache(dir: File, keepPath: String?) {
        val now = System.currentTimeMillis()
        val maxAge = ThemeOnlinePolicy.downloadCacheMaxAgeMs()
        dir.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val inUse = keepPath != null && file.absolutePath == keepPath
            if (ThemeOnlinePolicy.shouldDeleteDownloadCache(file.name, file.lastModified(), now, maxAge, inUse)) {
                file.delete()
            }
        }
    }

    private fun readEntryFromZipFile(file: File, name: String, maxBytes: Long): ByteArray {
        ZipFile(file).use { zf ->
            val entry = zf.getEntry(name) ?: throw ThemeOnlineException("主题包缺少 $name")
            if (entry.size > maxBytes) throw ThemeOnlineException("$name 超过大小上限")
            val stream = zf.getInputStream(entry)
            return readStreamLimited(stream, maxBytes)
        }
    }

    private fun readStreamLimited(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw ThemeOnlineException("内容超过大小上限")
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    // ---------- 安装下载 ----------

    /**
     * 下载完整主题包到私有缓存目录并做大小/Git blob 校验；不修改已安装主题目录。
     * 调用方再把文件交给 ThemeStore.prepareImport / commitImport。
     */
    suspend fun downloadPackage(
        context: Context,
        entry: ThemeOnlineEntry,
        handle: ThemeOnlineCancelHandle? = null,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null
    ): File = withContext(Dispatchers.IO) {
        if (!entry.canInstall) throw ThemeImportException(entry.parseError ?: "主题包不可用")
        val app = context.applicationContext
        ThemeOnlineNetwork.init(app)
        val downloadDir = File(app.cacheDir, "theme_online/download")
        val target = File(downloadDir, "${sha1Hex(entry.fileUrl)}.sftheme")
        pruneDownloadCache(downloadDir, target.absolutePath)
        val file = ThemeOnlineNetwork.downloadToFile(entry.fileUrl, target, MAX_PACKAGE_BYTES, handle, onProgress)
        if (entry.size > 0L && file.length() != entry.size) {
            file.delete()
            throw ThemeOnlineException("主题包大小与索引不一致")
        }
        val sha = entry.sha?.trim()
        if (!sha.isNullOrBlank() && sha.length == 40 && sha.matches(Regex("^[0-9a-fA-F]{40}$"))) {
            val actual = gitBlobSha1(file)
            if (!actual.equals(sha, ignoreCase = true)) {
                file.delete()
                throw ThemeOnlineException("主题包校验失败（内容与索引不一致）")
            }
        }
        file
    }

    private fun gitBlobSha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        digest.update("blob ${file.length()}\u0000".toByteArray(Charsets.UTF_8))
        file.inputStream().use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha1Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun encodePath(path: String): String = path.trim('/')
        .split('/')
        .filter { it.isNotEmpty() }
        .joinToString("/") { segment ->
            URLEncoder.encode(segment, "UTF-8").replace("+", "%20")
        }
}
