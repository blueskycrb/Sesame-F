package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class GuideExtensionPolicyTest {

    @Test
    public void loadingAndFallbackText() {
        assertEquals("正在加载使用说明…", GuideExtensionPolicy.loadingText());
        assertTrue(GuideExtensionPolicy.fallbackMarkdown().contains("使用说明"));
        assertTrue(GuideExtensionPolicy.fallbackMarkdown().contains("加载失败"));
    }

    @Test
    public void emptyPathIsRejected() {
        assertEquals(GuideExtensionPolicy.EMPTY_PATH_TEXT, GuideExtensionPolicy.validateWalkPathId(null));
        assertEquals(GuideExtensionPolicy.EMPTY_PATH_TEXT, GuideExtensionPolicy.validateWalkPathId(""));
        assertEquals(GuideExtensionPolicy.EMPTY_PATH_TEXT, GuideExtensionPolicy.validateWalkPathId("   "));
        assertEquals(GuideExtensionPolicy.EMPTY_PATH_TEXT, GuideExtensionPolicy.validateWalkPathId("\t\n"));
        assertEquals(GuideExtensionPolicy.EMPTY_PATH_TEXT, GuideExtensionPolicy.validateWalkPathId("\u3000"));
    }

    @Test
    public void validPathPasses() {
        assertNull(GuideExtensionPolicy.validateWalkPathId("123456"));
        assertNull(GuideExtensionPolicy.validateWalkPathId("  path_abc-1  "));
        assertTrue(GuideExtensionPolicy.isWalkPathIdValid("123456"));
        assertFalse(GuideExtensionPolicy.isWalkPathIdValid("  "));
    }

    @Test
    public void normalizeTrimsUnicodeWhitespace() {
        assertEquals("", GuideExtensionPolicy.normalize(null));
        assertEquals("", GuideExtensionPolicy.normalize("   "));
        assertEquals("abc", GuideExtensionPolicy.normalize(" abc "));
        assertEquals("abc", GuideExtensionPolicy.normalize("\u3000abc\t"));
    }

    @Test
    public void unknownRequestTextCarriesType() {
        assertEquals("未知的扩展请求：foo", GuideExtensionPolicy.unknownRequestText("foo"));
        assertEquals("未知的扩展请求：", GuideExtensionPolicy.unknownRequestText(null));
        assertEquals("未知的扩展请求：antForest", GuideExtensionPolicy.unknownRequestText("antForest"));
    }

    @Test
    public void clearQueueCopy() {
        assertEquals("清空自定义走路路径", GuideExtensionPolicy.clearQueueTitle());
        assertEquals("确认清空队列中的全部自定义走路路径？", GuideExtensionPolicy.clearQueueText());
        assertEquals("已发送清空队列请求", GuideExtensionPolicy.clearQueueSentText());
    }

    @Test
    public void pathSentTextUsesTrimmedId() {
        assertEquals("已发送路径ID：123", GuideExtensionPolicy.pathSentText(" 123 "));
        assertEquals("已发送路径ID：", GuideExtensionPolicy.pathSentText(null));
    }
}
