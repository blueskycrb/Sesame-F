package io.github.daqinshihuang.sesame.ui.miuix

import org.junit.Assert.assertEquals
import org.junit.Test

class LogAccountNamesTest {
    private val rows = listOf(Triple("u", "小明", "2：138****5678"), Triple("v", "清风", "1：ab****cd@qq.com"))
    private val index = mapOf("u" to 8, "v" to 3)

    @Test fun switchingRolesOffPreservesSelectionAndNumber() {
        val old = AccountRoles("u", null)
        assertEquals(true, old.enabled)
        assertEquals(false, AccountRoles(null, null).enabled)
        val hidden = old.copy(visible = false)
        assertEquals("u", hidden.primaryUid)
        assertEquals("2：小明", LogAccountNames.build(rows, index, true, hidden.visiblePrimaryUid).title("a8"))
        assertEquals("清风", LogAccountNames.build(rows, index, false, hidden.visiblePrimaryUid).title("a3"))
        val restored = hidden.copy(visible = true)
        assertEquals("主号 · 小明", LogAccountNames.build(rows, index, false, restored.visiblePrimaryUid).title("a8"))
        assertEquals("小号 · 清风", LogAccountNames.build(rows, index, false, restored.visiblePrimaryUid).title("a3"))
    }

    @Test fun logIndexIsIndependentOfDisplayNumber() {
        val names = LogAccountNames.build(rows, index, true, "u")
        assertEquals("主号 · 2：小明", names.title("a8"))
        assertEquals("小号 · 1：清风", names.title("a3"))
        assertEquals("公共及旧版", names.title("legacy"))
        assertEquals("账号9", names.title("a9"))
    }

    @Test fun hiddenNumberAndInlineMarkers() {
        val names = LogAccountNames.build(rows, index, false, "v")
        val raw = "[账号8]开始 [账号3]结束"
        assertEquals("[小号 · 小明]开始 [主号 · 清风]结束", names.render(raw))
        assertEquals("[账号8]开始 [主号 · 清风]结束", names.render(raw, true))
        assertEquals("未关联账号", names.title("a5"))
    }

    @Test fun oldOrAmbiguousIndexDoesNotGuessIdentity() {
        val names = LogAccountNames.build(rows, mapOf("u" to 3, "v" to 3), false, "u")
        assertEquals("未关联账号", names.title("a3"))
        assertEquals("清风", LogAccountNames.build(rows, index, false, "gone").title("a3"))
    }

    @Test fun sameNameUsesMaskedLogin() {
        val names = LogAccountNames.build(rows.map { it.copy(second = "同名") }, index, false, null)
        assertEquals("同名 · 138****5678", names.title("a8"))
        assertEquals("同名 · ab****cd@qq.com", names.title("a3"))
    }
}
