package io.github.daqinshihuang.sesame.ui

internal object LogDetail {
    const val LIMIT = 8192
    private val secret = Regex("""(?i)(["']?[\w-]{0,48}(?:token|password|secret|session_?id|cookie|authorization|auth_?code|open_?id|alisp_?code|js_?code)["']?\s*[:=]\s*).*""")
    private val number = Regex("""(?<!\d)(\d{3})\d{4,}(\d{4})(?!\d)""")
    private val mail = Regex("""[\w.+-]{1,100}@[\w.-]+""")
    fun line(raw: String): String {
        val masked = secret.replace(raw.take(LIMIT)) { it.groupValues[1] + "***" }
        return limit(number.replace(mail.replace(masked, "***@***")) {
            it.groupValues[1] + "****" + it.groupValues[2]
        } + if (raw.length > LIMIT) "…[已截断]" else "")
    }
    fun limit(text: String) = if (text.length <= LIMIT) text else text.take(LIMIT - 6) + "…[已截断]"
}
