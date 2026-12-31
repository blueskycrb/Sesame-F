package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CapturePolicyTest {

    @Test
    public void enabledTruthTable() {
        assertFalse(CapturePolicy.enabled(false, false, false));
        assertFalse(CapturePolicy.enabled(false, true, false));
        assertTrue(CapturePolicy.enabled(false, true, true));
        assertTrue(CapturePolicy.enabled(true, false, false));
        assertTrue(CapturePolicy.enabled(true, true, true));
    }

    /** 侵入性动作（注入 H5 脚本、挂 loadClass）只在「总开关 + 手动会话」同时开启时执行 */
    @Test
    public void sessionOnlyWhenAutoCaptureAndActive() {
        assertFalse(CapturePolicy.session(false, false));
        assertFalse(CapturePolicy.session(true, false));
        assertFalse(CapturePolicy.session(false, true));
        assertTrue(CapturePolicy.session(true, true));
        // PC 抓包记录（enabled 为 true）不代表会话已开
        assertTrue(CapturePolicy.enabled(true, false, false));
        assertFalse(CapturePolicy.session(false, false));
    }

    @Test
    public void urlFiltering() {
        assertTrue(CapturePolicy.isHttpUrl("https://m.3hours.taobao.com/donateStep/v2/donate?a=1"));
        assertTrue(CapturePolicy.isHttpUrl("http://example.com/api/task/list.json?x=1"));
        assertFalse(CapturePolicy.isHttpUrl("https://alicdn.com/a.png"));
        assertFalse(CapturePolicy.isHttpUrl("https://example.com/app.js?v=123"));
        assertFalse(CapturePolicy.isHttpUrl("https://example.com/a.png"));
        assertFalse(CapturePolicy.isHttpUrl("ftp://example.com/a"));
        assertFalse(CapturePolicy.isHttpUrl(null));
        assertTrue(CapturePolicy.isWsUrl("wss://example.com/ws"));
        assertFalse(CapturePolicy.isWsUrl("wss://mmstat.example.com/ws"));
        assertTrue(CapturePolicy.isAnyUrl("wss://example.com/ws"));
        assertFalse(CapturePolicy.isAnyUrl("not-a-url"));
    }

    @Test
    public void sensitiveHeaderMasking() {
        assertTrue(CapturePolicy.isSensitiveHeader("csr-token"));
        assertTrue(CapturePolicy.isSensitiveHeader("CSR-UUID"));
        assertTrue(CapturePolicy.isSensitiveHeader("Authorization"));
        assertFalse(CapturePolicy.isSensitiveHeader("content-type"));
        String token = "e8d23e67-be3d-4812-92f5-6d7d3b53060b";
        String masked = CapturePolicy.maskSensitiveHeader("csr-token", token);
        assertTrue(masked.startsWith("e8d2...") && masked.endsWith("(len=36)"));
        assertFalse(masked.contains(token));
        assertEquals("***(len=4)", CapturePolicy.maskSensitiveHeader("csr-token", "abcd"));
        assertEquals("application/json", CapturePolicy.maskSensitiveHeader("content-type", "application/json"));
    }

    @Test
    public void pendingTtlAndJsonBudget() {
        assertFalse(CapturePolicy.isPendingExpired(1000L, 1000L + CapturePolicy.PENDING_TTL_MS));
        assertTrue(CapturePolicy.isPendingExpired(1000L, 1001L + CapturePolicy.PENDING_TTL_MS));
        assertTrue(CapturePolicy.canParseJson(0, 0));
        assertTrue(CapturePolicy.canParseJson(CapturePolicy.MAX_JSON_DEPTH, CapturePolicy.MAX_JSON_NODES));
        assertFalse(CapturePolicy.canParseJson(CapturePolicy.MAX_JSON_DEPTH + 1, 0));
        assertFalse(CapturePolicy.canParseJson(0, CapturePolicy.MAX_JSON_NODES + 1));
    }

    @Test
    public void rateLimiter() {
        CapturePolicy.RateLimiter limiter = new CapturePolicy.RateLimiter(2, 3);
        assertTrue(limiter.tryAcquire(1000L));
        assertTrue(limiter.tryAcquire(1000L));
        assertFalse(limiter.tryAcquire(1000L));
        assertTrue(limiter.tryAcquire(2000L));
        assertFalse(limiter.tryAcquire(3000L));
        assertEquals(3L, limiter.totalAcquired());
    }

    @Test
    public void generatedJsUsesSingleSourceAndCoversBeacon() {
        String js = CapturePolicy.jsNetHook();
        assertTrue(js.contains("navigator.sendBeacon"));
        assertTrue(js.contains("__SESAME_NET__"));
        for (String host : CapturePolicy.BLACKLIST_HOSTS) {
            assertTrue("JS 应含黑名单 " + host, js.contains(host));
        }
        for (String suffix : CapturePolicy.STATIC_SUFFIXES) {
            assertTrue("JS 应含静态后缀 " + suffix, js.contains(suffix));
        }
    }

    @Test
    public void clipAndTexts() {
        assertEquals("", CapturePolicy.clipRecord(null));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CapturePolicy.MAX_LOG_LEN + 10; i++) sb.append('a');
        assertTrue(CapturePolicy.clipRecord(sb.toString()).endsWith("...(truncated)"));
        assertTrue(CapturePolicy.installFailureText("Foo", "boom").contains("Foo"));
        assertTrue(CapturePolicy.installSummaryText(3, 1).contains("成功=3"));
    }
}
