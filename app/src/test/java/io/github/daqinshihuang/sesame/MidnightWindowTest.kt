package io.github.daqinshihuang.sesame

import io.github.daqinshihuang.sesame.model.task.antMember.MidnightWindow
import org.junit.Assert.*
import org.junit.Test

class MidnightWindowTest {
    @Test fun midnightBoundary() {
        val midnight = java.time.Instant.parse("2026-12-31T16:00:00Z").toEpochMilli()
        assertEquals(midnight, MidnightWindow.next(midnight - 1))
        assertEquals(midnight + 86400000, MidnightWindow.next(midnight))
        assertFalse(MidnightWindow.open(midnight - 1, midnight))
        assertTrue(MidnightWindow.open(midnight, midnight))
        assertFalse(MidnightWindow.open(midnight + 15000, midnight))
    }
}
