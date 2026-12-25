package io.github.daqinshihuang.sesame

import io.github.daqinshihuang.sesame.util.RuntimeLogs
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class RuntimeLogsTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun separateAccountsAndLegacy() {
        val root = temp.root
        val legacy = temp.newFile("runtime.20261220-000000.000.log")
        for (i in listOf(1, 10)) {
            val key = RuntimeLogs.key("账号$i")
            val folder = temp.newFolder(key)
            val log = File(folder, "runtime.$key.20261222-002200.000.log")
            log.writeText(key)
            assertEquals(log, RuntimeLogs.resolve(root, log.name))
            assertEquals("runtime.20261222-002200.000.log", RuntimeLogs.chronological(log.name))
        }
        File(root, "a1/runtime.a10.fake.log").writeText("invalid")
        assertEquals("", RuntimeLogs.key("账号../1"))
        val files = RuntimeLogs.list(root)
        assertEquals(3, files.size)
        assertEquals("a1", files.single { RuntimeLogs.matches(it.name, "runtime.a1") }.readText())
        assertEquals(legacy, files.single { RuntimeLogs.matches(it.name, "runtime.legacy") })
    }
}
