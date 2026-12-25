package io.github.daqinshihuang.sesame.ui.theme.online

import java.net.URI

/** 主题条目的实际来源类型（决定来源标签的显示方式）。 */
enum class ThemeOriginKind {
    /** 主仓库 docs/samples 的官方示例主题 */
    OFFICIAL,
    /** 来自 GitHub 仓库的主题 */
    REPO,
    /** 来自 .sftheme 直链的主题 */
    DIRECT
}

/** 订阅条目的类型。 */
enum class SubscriptionKind {
    REPO,
    DIRECT,
    TEXT
}

/**
 * 在线主题列表中的一条主题。
 * themeJson 保存从远程主题包中按需读到的 theme.json 文本，便于缓存列表与离线展示。
 */
data class ThemeOnlineEntry(
    val fileUrl: String,
    val originKind: ThemeOriginKind,
    val owner: String? = null,
    /** 仓库路径展示，如 owner/repo 或 owner/repo/subdir */
    val repoPath: String? = null,
    val fileName: String = "theme.sftheme",
    val size: Long = 0L,
    val sha: String? = null,
    val themeJson: String? = null,
    val themeId: String = "",
    val themeTitle: String = "",
    val author: String = "",
    val version: String = "",
    val description: String = "",
    val minAppVersion: String? = null,
    val parseError: String? = null
) {
    val key: String get() = fileUrl

    /** 来源标签：官方 / 仓库用户名 / 二级域名 */
    val sourceLabel: String
        get() = when (originKind) {
            ThemeOriginKind.OFFICIAL -> "官方"
            ThemeOriginKind.REPO -> owner?.takeIf { it.isNotBlank() } ?: "仓库"
            ThemeOriginKind.DIRECT -> displayDomain(fileUrl)
        }

    val hasMetadata: Boolean get() = themeJson != null

    val canInstall: Boolean get() = parseError == null && themeJson != null && themeId.isNotBlank()

    fun subtitle(): String {
        val parts = ArrayList<String>(3)
        if (author.isNotBlank()) parts.add(author)
        if (version.isNotBlank()) parts.add("v$version")
        if (size > 0L) parts.add(formatSize(size))
        return parts.joinToString(" · ")
    }
}

/**
 * 订阅管理里的一条订阅记录（按用户输入的 URL 解析）。
 * 纯文本直链会在 linkCount 中记录文本里的链接数量，实际主题条目都归到 entries。
 */
data class SubscriptionSource(
    val url: String,
    val kind: SubscriptionKind,
    val label: String = "",
    val owner: String? = null,
    val repo: String? = null,
    val ok: Boolean = true,
    val error: String? = null,
    val linkCount: Int = 0,
    val innerFailed: Int = 0,
    val entries: List<ThemeOnlineEntry> = emptyList(),
    val updatedAt: Long = 0L
) {
    fun statusSummary(): String = when {
        !ok -> "解析失败：${error?.takeIf { it.isNotBlank() } ?: "未知错误"}"
        kind == SubscriptionKind.TEXT -> buildString {
            append("$linkCount 条链接 → ${entries.size} 个主题")
            if (innerFailed > 0) append(" · $innerFailed 条失败")
        }
        kind == SubscriptionKind.DIRECT -> {
            if (entries.isEmpty()) "未解析到主题包" else "1 个主题"
        }
        else -> {
            if (entries.isEmpty()) "未找到 .sftheme 主题包" else "${entries.size} 个主题"
        }
    }

    /** 订阅管理页的标题：仓库显示用户名，直链/文本显示二级域名 */
    val displayLabel: String
        get() = label.ifBlank {
            when (kind) {
                SubscriptionKind.REPO -> owner?.takeIf { it.isNotBlank() } ?: "仓库"
                else -> displayDomain(url)
            }
        }
}

/** 输入链接的解析结果。 */
sealed class ParsedInputLink {
    data class Repo(
        val owner: String,
        val repo: String,
        val branch: String? = null,
        val subPath: String = ""
    ) : ParsedInputLink()

    data class Direct(val url: String) : ParsedInputLink()

    data class Text(val url: String) : ParsedInputLink()
}

fun displayDomain(url: String): String {
    val host = runCatching { URI(url).host }.getOrNull()
        ?.lowercase()
        ?.removePrefix("www.")
        ?: url.substringAfter("://", "")
            .substringBefore('/')
            .substringBefore(':')
            .lowercase()
    if (host.isBlank()) return "链接"
    if (host == "localhost" || host.matches(Regex("^\\d+(\\.\\d+){3}$"))) return host
    val parts = host.split('.').filter { it.isNotBlank() }
    if (parts.size <= 1) return host
    var idx = parts.size - 2
    val last = parts.last()
    val second = parts[idx]
    // 常见二级公共后缀（example.com.cn 等）再退一级，只保留可注册的二级主体
    if (last.length == 2 && second in setOf("com", "net", "org", "gov", "edu", "co", "ac")) {
        idx--
    }
    if (idx < 0) idx = 0
    return parts[idx]
}

fun fileNameFromUrl(url: String): String {
    val path = runCatching { URI(url).rawPath }.getOrNull() ?: url
    val name = path.substringAfterLast('/')
    return name.takeIf { it.isNotBlank() } ?: "theme.sftheme"
}

fun formatSize(bytes: Long): String = when {
    bytes <= 0L -> ""
    bytes < 1024L -> "${bytes}B"
    bytes < 1024L * 1024L -> String.format(java.util.Locale.ROOT, "%.1fKB", bytes / 1024.0)
    else -> String.format(java.util.Locale.ROOT, "%.2fMB", bytes / (1024.0 * 1024.0))
}
