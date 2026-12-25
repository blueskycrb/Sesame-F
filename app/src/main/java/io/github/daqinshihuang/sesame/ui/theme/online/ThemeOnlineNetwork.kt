package io.github.daqinshihuang.sesame.ui.theme.online

import android.content.Context
import android.os.SystemClock
import io.github.daqinshihuang.sesame.update.UpdateSources
import io.github.daqinshihuang.sesame.util.HttpClientProvider
import io.github.daqinshihuang.sesame.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.URI
import java.util.concurrent.TimeUnit

/** 在线主题下载/预览请求的可取消句柄。 */
class ThemeOnlineCancelHandle {
    @Volatile
    private var cancelled = false

    @Volatile
    private var call: Call? = null

    internal val isCancelled: Boolean get() = cancelled

    internal fun attach(newCall: Call?) {
        call = newCall
        if (cancelled) newCall?.cancel()
    }

    internal fun detach(oldCall: Call) {
        if (call === oldCall) call = null
    }

    fun cancel() {
        cancelled = true
        runCatching { call?.cancel() }
    }
}

class ThemeOnlineCancelledException : Exception("下载已取消")

class ThemeOnlineException(message: String) : Exception(message)

/** 远程服务器（或镜像）不支持 Range 时抛出，调用方回退为整包临时读取。 */
internal class RangeUnsupportedException(message: String) : Exception(message)

/**
 * 在线主题网络层：复用应用内更新的直连 / GitHub 镜像回退。
 * 只有 GitHub 域名的 URL 会追加镜像前缀，其它 HTTPS 直链直连。
 */
internal object ThemeOnlineNetwork {
    private const val USER_AGENT = "SesameF-ThemeOnline"

    private val client: OkHttpClient by lazy {
        HttpClientProvider.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    @Volatile
    private var preferredSource: String? = null

    @Volatile
    private var prefs: ThemeOnlinePrefs? = null

    fun init(context: Context) {
        if (prefs != null) return
        synchronized(this) {
            if (prefs != null) return
            val p = ThemeOnlinePrefs(context)
            prefs = p
            preferredSource = p.lastSource
        }
    }

    private fun isGithubUrl(url: String): Boolean {
        val host = runCatching { URI(url).host }.getOrNull()?.lowercase() ?: return false
        return host == "github.com" ||
            host == "www.github.com" ||
            host == "api.github.com" ||
            host == "raw.githubusercontent.com" ||
            host.endsWith(".githubusercontent.com") ||
            host == "codeload.github.com" ||
            host == "objects.githubusercontent.com"
    }

    private fun candidates(url: String): List<Pair<String, String>> =
        if (isGithubUrl(url)) UpdateSources.candidates(url, preferredSource)
        else listOf(UpdateSources.SOURCE_DIRECT to url)

    private fun rememberSource(sourceId: String) {
        preferredSource = sourceId
        runCatching { prefs?.lastSource = sourceId }
    }

    suspend fun fetchText(url: String, maxBytes: Long = 512 * 1024): String =
        String(fetchBytes(url, maxBytes), Charsets.UTF_8)

    suspend fun fetchBytes(url: String, maxBytes: Long = 512 * 1024): ByteArray =
        withContext(Dispatchers.IO) {
            var lastError: Throwable? = null
            for ((sourceId, candidateUrl) in candidates(url)) {
                try {
                    val request = Request.Builder()
                        .url(candidateUrl)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", "application/vnd.github+json, text/plain, */*")
                        .build()
                    val bytes = client.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) throw IOException(httpMessage(response.code))
                        val body = response.body
                        if (body.contentLength() > maxBytes) throw ThemeOnlineException("返回内容超过大小上限")
                        readLimited(body.byteStream(), maxBytes)
                    }
                    rememberSource(sourceId)
                    return@withContext bytes
                } catch (e: Throwable) {
                    lastError = e
                    Log.i("ThemeOnline", "请求失败 source=$sourceId url=$candidateUrl: ${e.message}")
                }
            }
            throw ThemeOnlineException("网络请求失败：${lastError?.message ?: "请检查网络后重试"}")
        }

    /** 探测远程文件总大小（Range 0-0）；不支持 Range 时抛出 [RangeUnsupportedException]。 */
    suspend fun probeTotalSize(url: String): Long = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        var rangeUnsupported = false
        for ((sourceId, candidateUrl) in candidates(url)) {
            try {
                val request = Request.Builder()
                    .url(candidateUrl)
                    .header("User-Agent", USER_AGENT)
                    .header("Range", "bytes=0-0")
                    .build()
                val total = client.newCall(request).execute().use { response ->
                    when (response.code) {
                        200 -> throw RangeUnsupportedException("服务器不支持 Range 请求")
                        206 -> {
                            val contentRange = response.header("Content-Range")
                            parseTotalFromContentRange(contentRange)
                                ?: throw RangeUnsupportedException("服务器未返回文件大小")
                        }
                        else -> throw IOException(httpMessage(response.code))
                    }
                }
                rememberSource(sourceId)
                return@withContext total
            } catch (e: RangeUnsupportedException) {
                rangeUnsupported = true
                lastError = e
            } catch (e: Throwable) {
                lastError = e
                Log.i("ThemeOnline", "探测大小失败 source=$sourceId: ${e.message}")
            }
        }
        if (rangeUnsupported) throw RangeUnsupportedException(lastError?.message ?: "服务器不支持 Range 请求")
        throw ThemeOnlineException("网络请求失败：${lastError?.message ?: "请检查网络后重试"}")
    }

    /** 读取远程文件的字节区间（闭区间 [start, end]）；服务器不支持 Range 时抛出 [RangeUnsupportedException]。 */
    suspend fun fetchRange(url: String, start: Long, end: Long, maxBytes: Long = 16L * 1024 * 1024): ByteArray =
        withContext(Dispatchers.IO) {
            if (start < 0 || end < start) throw ThemeOnlineException("无效的范围请求")
            val expected = end - start + 1
            if (expected > maxBytes) throw ThemeOnlineException("请求内容超过大小上限")
            var lastError: Throwable? = null
            var rangeUnsupported = false
            for ((sourceId, candidateUrl) in candidates(url)) {
                try {
                    val request = Request.Builder()
                        .url(candidateUrl)
                        .header("User-Agent", USER_AGENT)
                        .header("Range", "bytes=$start-$end")
                        .build()
                    val bytes = client.newCall(request).execute().use { response ->
                        when (response.code) {
                            200 -> throw RangeUnsupportedException("服务器不支持 Range 请求")
                            206 -> {
                                val body = response.body
                                if (body.contentLength() > maxBytes) throw ThemeOnlineException("返回内容超过大小上限")
                                readLimited(body.byteStream(), maxBytes)
                            }
                            else -> throw IOException(httpMessage(response.code))
                        }
                    }
                    if (bytes.isEmpty()) throw IOException("返回内容为空")
                    rememberSource(sourceId)
                    return@withContext bytes
                } catch (e: RangeUnsupportedException) {
                    rangeUnsupported = true
                    lastError = e
                } catch (e: Throwable) {
                    lastError = e
                    Log.i("ThemeOnline", "范围读取失败 source=$sourceId: ${e.message}")
                }
            }
            if (rangeUnsupported) throw RangeUnsupportedException(lastError?.message ?: "服务器不支持 Range 请求")
            throw ThemeOnlineException("网络请求失败：${lastError?.message ?: "请检查网络后重试"}")
        }

    /** 下载完整文件到目标路径；支持直连/镜像回退、进度与取消。 */
    suspend fun downloadToFile(
        url: String,
        target: File,
        maxBytes: Long,
        handle: ThemeOnlineCancelHandle? = null,
        onProgress: ((downloaded: Long, total: Long) -> Unit)? = null
    ): File = withContext(Dispatchers.IO) {
        target.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val part = File(target.absolutePath + ".part")
        var lastError: Throwable? = null
        for ((sourceId, candidateUrl) in candidates(url)) {
            if (handle?.isCancelled == true) throw ThemeOnlineCancelledException()
            part.delete()
            var call: Call? = null
            try {
                val request = Request.Builder()
                    .url(candidateUrl)
                    .header("User-Agent", USER_AGENT)
                    .build()
                val newCall = client.newCall(request)
                call = newCall
                handle?.attach(newCall)
                var downloaded = 0L
                var total = 0L
                newCall.execute().use { response ->
                    if (!response.isSuccessful) throw IOException(httpMessage(response.code))
                    val body = response.body
                    total = body.contentLength()
                    if (total > maxBytes) throw ThemeOnlineException("文件超过大小上限")
                    FileOutputStream(part).use { output ->
                        body.byteStream().use { input ->
                            val buffer = ByteArray(16 * 1024)
                            var lastNotify = 0L
                            while (true) {
                                if (handle?.isCancelled == true) throw ThemeOnlineCancelledException()
                                val read = input.read(buffer)
                                if (read < 0) break
                                downloaded += read
                                if (downloaded > maxBytes) throw ThemeOnlineException("文件超过大小上限")
                                output.write(buffer, 0, read)
                                val now = SystemClock.elapsedRealtime()
                                if (now - lastNotify >= 120L || (total > 0 && downloaded >= total)) {
                                    onProgress?.invoke(downloaded, total)
                                    lastNotify = now
                                }
                            }
                            output.flush()
                            onProgress?.invoke(downloaded, total)
                        }
                    }
                }
                if (handle?.isCancelled == true) throw ThemeOnlineCancelledException()
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                rememberSource(sourceId)
                return@withContext target
            } catch (e: ThemeOnlineCancelledException) {
                call?.let { handle?.detach(it) }
                part.delete()
                throw e
            } catch (t: Throwable) {
                call?.let { handle?.detach(it) }
                part.delete()
                if (handle?.isCancelled == true) throw ThemeOnlineCancelledException()
                lastError = t
                Log.i("ThemeOnline", "下载失败 source=$sourceId: ${t.message}")
            }
        }
        throw ThemeOnlineException("下载失败：${lastError?.message ?: "请检查网络后重试"}")
    }

    private fun readLimited(input: InputStream, maxBytes: Long): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        input.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) throw ThemeOnlineException("返回内容超过大小上限")
                out.write(buffer, 0, read)
            }
        }
        return out.toByteArray()
    }

    private fun parseTotalFromContentRange(value: String?): Long? {
        if (value.isNullOrBlank()) return null
        return Regex("bytes\\s+\\d+-\\d+/(\\d+)", RegexOption.IGNORE_CASE)
            .find(value)
            ?.groupValues
            ?.getOrNull(1)
            ?.toLongOrNull()
            ?.takeIf { it > 0L }
    }

    private fun httpMessage(code: Int): String = when (code) {
        401 -> "需要授权访问（HTTP 401）"
        403 -> "访问受限或触发 GitHub 限流（HTTP 403），请稍后重试"
        404 -> "链接不存在或无权访问（HTTP 404）"
        429 -> "请求过于频繁（HTTP 429），请稍后重试"
        else -> "请求失败（HTTP $code）"
    }
}
