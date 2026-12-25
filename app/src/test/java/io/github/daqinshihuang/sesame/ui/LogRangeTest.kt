package io.github.daqinshihuang.sesame.ui

import org.junit.Assert.*
import org.junit.Test
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.StringWriter
import java.time.LocalDateTime

class LogRangeTest {
    @get:Rule val dir = TemporaryFolder()
    private val from = LocalDateTime.parse("2026-12-21T23:59")
    private val end = from.plusMinutes(2)
    @Test fun midnightAndStack() {
        val file = dir.newFile("runtime.20261221-230000.001.log")
        file.writeText("23:58:59.999 before\n23:59:00.000 selected\n  at Example\n00:00:59.999 last\n00:01:00.000 outside\n  excluded")
        val out = StringWriter()
        assertEquals(2, LogRange.write(listOf(file), from, end, out))
        assertTrue(out.toString().contains("selected\n  at Example\n00:00:59.999 last"))
        assertFalse(out.toString().contains("before"))
        assertFalse(out.toString().contains("outside"))
        assertFalse(out.toString().contains("excluded"))
    }
    @Test fun dailyAndMultipleSegments() {
        val files = listOf("record.2026-12-22.log","runtime.20261222-000000.001.log").map {
            dir.newFile(it).apply { writeText("00:00:15.000 ok") }
        }
        assertEquals(2, LogRange.write(files + files, from, end, StringWriter()))
    }
    @Test fun noMatchNeverSharesWholeFile() {
        val file = dir.newFile("error.2026-12-21.log").apply { writeText("preamble\n12:00:00.123 private") }
        val out = StringWriter()
        assertEquals(0, LogRange.write(listOf(file), from, end, out))
        assertEquals("", out.toString())
    }
    @Test(expected = IllegalArgumentException::class) fun invalidInterval() {
        LogRange.write(emptyList(), end, from, StringWriter())
    }
}
