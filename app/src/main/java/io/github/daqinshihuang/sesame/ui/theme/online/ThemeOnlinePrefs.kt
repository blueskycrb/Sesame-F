package io.github.daqinshihuang.sesame.ui.theme.online

import android.content.Context
import android.content.SharedPreferences
import java.io.File

/**
 * 在线主题独立偏好存储。
 * 订阅按纯文本保存（每行一个 URL）；解析缓存写在私有目录文件里，不并入 AppConfig / ConfigV2。
 */
class ThemeOnlinePrefs(context: Context) {
    private val app = context.applicationContext
    private val prefs: SharedPreferences = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val cacheFile = File(app.filesDir, "theme_online/cache.json")

    var subscriptionsText: String
        get() = prefs.getString(KEY_SUBSCRIPTIONS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SUBSCRIPTIONS, value).apply()

    var lastSource: String?
        get() = prefs.getString(KEY_LAST_SOURCE, null)
        set(value) = prefs.edit().putString(KEY_LAST_SOURCE, value).apply()

    fun subscriptionUrls(): List<String> = subscriptionsText
        .split('\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

    fun saveSubscriptionUrls(urls: List<String>) {
        subscriptionsText = urls
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString("\n")
    }

    fun readCacheJson(): String? {
        if (!cacheFile.isFile) return null
        return runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull()
    }

    fun writeCacheJson(json: String) {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val temp = File(cacheFile.absolutePath + ".tmp")
            temp.writeText(json, Charsets.UTF_8)
            if (cacheFile.exists()) cacheFile.delete()
            if (!temp.renameTo(cacheFile)) {
                temp.copyTo(cacheFile, overwrite = true)
                temp.delete()
            }
        }
    }

    companion object {
        private const val PREFS_NAME = "sesame_theme_online"
        private const val KEY_SUBSCRIPTIONS = "subscriptions_text"
        private const val KEY_LAST_SOURCE = "last_download_source"
    }
}
