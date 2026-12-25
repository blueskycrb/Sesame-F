package io.github.daqinshihuang.sesame.ui

import org.junit.Assert.*
import org.junit.Test

class LogDetailTest {
    @Test fun preservesDiagnostics() {
        val line = "AccountSwitchController ResultStatus=1014 at sample.Worker.run(Worker.java:32)"
        assertEquals(line, LogDetail.line(line))
    }

    @Test fun hidesSensitiveFields() {
        val line = LogDetail.line("""13812345678 user@example.com {"access_token":"sensitive"}""")
        assertFalse(line.contains("12345678"))
        assertFalse(line.contains("user@example.com"))
        assertFalse(line.contains("sensitive"))
        assertFalse(LogDetail.line("Authorization: Bearer abc").contains("abc"))
    }

    @Test fun boundsLongMessages() {
        val line = LogDetail.line("x".repeat(10000))
        assertTrue(line.length <= LogDetail.LIMIT)
        assertTrue(line.endsWith("[已截断]"))
    }
}
