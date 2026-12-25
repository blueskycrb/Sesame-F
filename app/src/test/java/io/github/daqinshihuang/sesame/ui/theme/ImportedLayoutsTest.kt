package io.github.daqinshihuang.sesame.ui.theme

import io.github.daqinshihuang.sesame.ui.theme.layouts.HomeStyle
import io.github.daqinshihuang.sesame.ui.theme.layouts.resolveNativeLayout
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ImportedLayoutsTest {
    @Test
    fun samplesKeepTheirLayoutAndFallbackAfterRoundTrip() {
        val samples = File("../docs/samples")
        val ids = setOf("blue", "sun", "lilac", "sea", "mint", "date")
        for (id in ids) {
            ZipFile(File(samples, "sf43-$id.sftheme")).use { zip ->
                val json = zip.getInputStream(zip.getEntry("theme.json")).bufferedReader().use { it.readText() }
                val theme = ThemeParser.parse(json)
                assertEquals("sf43-$id", theme.id)
                for (file in listOfNotNull(theme.backgroundLight, theme.backgroundDark, theme.preview)) {
                    assertNotNull(file, zip.getEntry(file))
                }
                val restored = ThemeParser.parse(ThemeParser.toJson(theme))
                assertEquals(HomeStyle.valueOf(id.uppercase()), resolveNativeLayout(restored))
                assertEquals("column", restored.pages.getValue("home").type)
                assertEquals("logsPage", restored.pages.getValue("logs").type)
            }
        }
    }

    @Test
    fun ordinaryAndUnknownThemesUseDefaultRenderer() {
        val theme = ThemeParser.parse(
            """{"schema":2,"id":"demo","name":"Demo","pages":{"home":{"type":"text","text":"ok"}}}"""
        )
        assertNull(resolveNativeLayout(theme))
        val node = theme.pages.getValue("home").copy(props = mapOf("sesameLayout" to "UNKNOWN"))
        assertNull(resolveNativeLayout(theme.copy(pages = mapOf("home" to node))))
    }
}
