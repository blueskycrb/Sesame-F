package io.github.daqinshihuang.sesame.ui.theme.online

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeOnlineInputTest {

    @Test
    fun githubLinksAreParsedByKind() {
        val repo = ThemeOnlineRepository.parseInputLink("https://github.com/Daqinshihuang/Sesame-F")
        assertTrue(repo is ParsedInputLink.Repo)
        repo as ParsedInputLink.Repo
        assertEquals("Daqinshihuang", repo.owner)
        assertEquals("Sesame-F", repo.repo)
        assertNull(repo.branch)
        assertEquals("", repo.subPath)

        val tree = ThemeOnlineRepository.parseInputLink(
            "https://github.com/Daqinshihuang/Sesame-F/tree/main/docs/samples"
        )
        assertTrue(tree is ParsedInputLink.Repo)
        tree as ParsedInputLink.Repo
        assertEquals("main", tree.branch)
        assertEquals("docs/samples", tree.subPath)

        val packageBlob = ThemeOnlineRepository.parseInputLink(
            "https://github.com/Daqinshihuang/Sesame-F/blob/main/docs/samples/sakura-pink.sftheme"
        )
        assertTrue(packageBlob is ParsedInputLink.Direct)
        assertEquals(
            "https://raw.githubusercontent.com/Daqinshihuang/Sesame-F/main/docs/samples/sakura-pink.sftheme",
            (packageBlob as ParsedInputLink.Direct).url
        )

        val textBlob = ThemeOnlineRepository.parseInputLink(
            "https://github.com/Daqinshihuang/Sesame-F/blob/main/docs/samples/README.md"
        )
        assertTrue(textBlob is ParsedInputLink.Text)
        assertEquals(
            "https://raw.githubusercontent.com/Daqinshihuang/Sesame-F/main/docs/samples/README.md",
            (textBlob as ParsedInputLink.Text).url
        )
    }

    @Test
    fun directAndTextLinksNeedHttps() {
        val direct = ThemeOnlineRepository.parseInputLink("https://example.com/theme.sftheme")
        assertTrue(direct is ParsedInputLink.Direct)

        val text = ThemeOnlineRepository.parseInputLink("https://example.com/list")
        assertTrue(text is ParsedInputLink.Text)

        assertNull(ThemeOnlineRepository.parseInputLink("http://example.com/theme.sftheme"))
        assertNull(ThemeOnlineRepository.parseInputLink("https://github.com/owner/repo/issues/1"))
    }

    @Test
    fun sourceLabelsUseUsernameAndSecondLevelDomain() {
        val official = ThemeOnlineEntry(
            fileUrl = "https://raw.githubusercontent.com/a/b/main/c.sftheme",
            originKind = ThemeOriginKind.OFFICIAL
        )
        assertEquals("官方", official.sourceLabel)

        val repo = ThemeOnlineEntry(
            fileUrl = "https://raw.githubusercontent.com/huxc573/Sesame-F/main/c.sftheme",
            originKind = ThemeOriginKind.REPO,
            owner = "huxc573"
        )
        assertEquals("huxc573", repo.sourceLabel)

        assertEquals("example", displayDomain("https://example.com/a.sftheme"))
        assertEquals("githubusercontent", displayDomain("https://raw.githubusercontent.com/a/b/c.sftheme"))
        assertEquals("example", displayDomain("https://www.example.co.uk/a.sftheme"))
        assertEquals("theme.sftheme", fileNameFromUrl("https://example.com/themes/theme.sftheme?raw=1"))
    }
}
