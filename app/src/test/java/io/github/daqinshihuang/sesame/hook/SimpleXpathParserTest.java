package io.github.daqinshihuang.sesame.hook;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class SimpleXpathParserTest {

    @Test
    public void contentDescOnlyMatchesCaptchaText() {
        FakeNode weather = new FakeNode("View", null, "阴 0℃");
        FakeNode provider = new FakeNode("View", null, "网页由 render.alipay.com 提供");
        FakeNode captcha = new FakeNode("View", null, "向右滑动验证");
        FakeNode root = new FakeNode("ViewGroup", null, null, weather, provider, captcha);

        List<SimpleViewImage> result = SimpleXpathParser.evaluate(
                root, "//View[contains(@content-desc,'滑动验证')]");

        assertEquals(1, result.size());
        assertSame(captcha, result.get(0));
    }

    @Test
    public void unsupportedQueryDoesNotFallBackToAllViews() {
        FakeNode weather = new FakeNode("View", "阴 0℃", null);
        FakeNode provider = new FakeNode("View", "网页由 render.alipay.com 提供", null);
        FakeNode root = new FakeNode("ViewGroup", null, null, weather, provider);

        List<SimpleViewImage> result = SimpleXpathParser.evaluate(
                root, "//View[contains(@text,'阴')][@unexpected='value']");

        assertTrue("不支持的完整查询必须返回空列表，不能退化成 //View", result.isEmpty());
    }

    @Test
    public void ordinaryTextQueryStillMatchesRecursively() {
        FakeNode captcha = new FakeNode("TextView", "向右滑动验证", null);
        FakeNode child = new FakeNode("ViewGroup", null, null, captcha);
        FakeNode root = new FakeNode("ViewGroup", null, null,
                new FakeNode("TextView", "首页", null), child);

        List<SimpleViewImage> result = SimpleXpathParser.evaluate(
                root, "//TextView[contains(@text,'滑动验证')]");

        assertEquals(Collections.singletonList(captcha), result);
    }

    /** 不启动 Android 运行时，只提供 XPath 遍历需要的节点属性。 */
    private static final class FakeNode extends SimpleViewImage {
        private final String type;
        private final String text;
        private final String contentDescription;
        private final List<SimpleViewImage> children;

        FakeNode(String type, String text, String contentDescription, SimpleViewImage... children) {
            super(null);
            this.type = type;
            this.text = text;
            this.contentDescription = contentDescription;
            this.children = Arrays.asList(children);
        }

        @Override
        public String getType() {
            return type;
        }

        @Override
        public Object attribute(String key) {
            if (SimpleViewImage.TEXT.equals(key)) {
                return text;
            }
            if (SimpleViewImage.CONTENT_DESCRIPTION.equals(key) || "content-desc".equals(key)) {
                return contentDescription;
            }
            return null;
        }

        @Override
        public List<SimpleViewImage> getChildren() {
            return children;
        }
    }
}
