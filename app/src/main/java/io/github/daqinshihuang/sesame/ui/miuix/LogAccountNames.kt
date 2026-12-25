package io.github.daqinshihuang.sesame.ui.miuix

/** 日志目录使用固定编号，配置页的显示编号允许重排。两者只通过 UID 关联。 */
internal data class LogAccountNames(val titles: Map<String, String>, val showNumber: Boolean) {
    fun title(key: String): String = when (key) {
        "legacy" -> "公共及旧版"
        "" -> ""
        else -> titles[key] ?: if (showNumber) "账号" + key.drop(1) else "未关联账号"
    }

    fun render(body: String, keepPrefix: Boolean = false): String {
        if (!body.contains("[账号")) return body
        return marker.replace(body) {
            if (keepPrefix && it.range.first == 0) it.value
            else "[" + title("a" + it.groupValues[1]) + "]"
        }
    }

    companion object {
        private val marker = Regex("""\[账号([1-9]\d{0,9})]""")

        fun build(rows: List<Triple<String?, String, String?>>, index: Map<String, Int>,
                  showNumber: Boolean, primary: String?): LogAccountNames {
            val main = primary?.takeIf { id -> rows.any { it.first == id } }
            val duplicates = rows.groupingBy { it.second }.eachCount()
            val counts = index.values.groupingBy { it }.eachCount()
            val names = mutableMapOf<String, String>()
            for ((uid, name, summary) in rows) {
                if (uid == null) continue
                val serial = index[uid]?.takeIf { it > 0 && counts[it] == 1 } ?: continue
                val number = summary?.substringBefore('：')?.toIntOrNull() ?: serial
                val role = when {
                    main == null -> ""
                    uid == main -> "主号 · "
                    else -> "小号 · "
                }
                val masked = summary?.substringAfter('：', "").orEmpty()
                val extra = if (!showNumber && (duplicates[name] ?: 0) > 1 && '*' in masked) " · $masked" else ""
                names["a$serial"] = role + (if (showNumber) "$number：" else "") + name + extra
            }
            return LogAccountNames(names, showNumber)
        }
    }
}
