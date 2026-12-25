package io.github.daqinshihuang.sesame.ui

import java.io.File
import java.io.Writer
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

internal object LogRange {
    private val dated = Regex("""\.(\d{4}-\d{2}-\d{2}|\d{8})(?:-(\d{6})\.\d{3})?\.log$""")
    private val clock = Regex("""^(\d{2}:\d{2}:\d{2}(?:\.\d{1,9})?)(?:\s|$)""")
    private val stamp = DateTimeFormatter.ofPattern("HHmmss")

    // 运行日志按 24 小时切段，首条记录可能在午夜之后。以文件名的起始时刻为基准，
    // 不用修改时间，也不因不同线程的毫秒级乱序而多算一天。
    fun write(files: List<File>, from: LocalDateTime, until: LocalDateTime, out: Writer): Int {
        require(from < until)
        var count = 0
        for (file in files.distinct().sortedBy { it.name }) {
            val groups = dated.find(file.name)?.groupValues ?: continue
            val day = runCatching { LocalDate.parse(groups[1].replace("-", ""), DateTimeFormatter.BASIC_ISO_DATE) }
                .getOrNull() ?: continue
            if (day > until.toLocalDate() || day.plusDays(1) < from.toLocalDate()) continue
            val start = groups[2].takeIf { it.isNotEmpty() }?.let { LocalTime.parse(it, stamp) }
            var include = false
            var header = false
            file.forEachLine(Charsets.UTF_8) { line ->
                val time = clock.find(line)?.groupValues?.get(1)
                if (time != null) {
                    val t = runCatching { LocalTime.parse(time) }.getOrNull()
                    val date = if (start != null && t != null && t.isBefore(start)) day.plusDays(1) else day
                    val at = t?.let { date.atTime(it) }
                    include = at != null && at >= from && at < until
                    if (include) count++
                }
                if (include) {
                    if (!header) {
                        out.write("===== " + file.name + " =====\n")
                        header = true
                    }
                    out.write(line)
                    out.write("\n")
                }
            }
        }
        return count
    }
}
