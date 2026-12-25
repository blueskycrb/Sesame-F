package io.github.daqinshihuang.sesame.util;

import org.junit.Test;

import static org.junit.Assert.*;

/**
 * STEP 5.3 回归：诊断日志摘要化必须零值泄漏敏感字段。
 */
public class ResponseBriefTest {

    @Test
    public void sensitiveKeyDetection() {
        assertTrue(ResponseBrief.isSensitiveKey("token"));
        assertTrue(ResponseBrief.isSensitiveKey("access_token"));
        assertTrue(ResponseBrief.isSensitiveKey("openId"));
        assertTrue(ResponseBrief.isSensitiveKey("open_id"));
        assertTrue(ResponseBrief.isSensitiveKey("Cookie"));
        assertTrue(ResponseBrief.isSensitiveKey("userId"));
        assertFalse(ResponseBrief.isSensitiveKey("rewardName"));
        assertFalse(ResponseBrief.isSensitiveKey("count"));
        assertFalse(ResponseBrief.isSensitiveKey(null));
    }

    @Test
    public void summarizeKeepsOnlyFieldNamesAndTypes() {
        String raw = "{\"code\":\"OK\",\"data\":{\"token\":\"SECRET-123\",\"openId\":\"u999\","
                + "\"count\":5,\"ok\":true,\"items\":[{\"name\":\"a\",\"uid\":\"x\"}]}}";
        String s = ResponseBrief.summarize(raw);
        assertTrue(s.contains("code:str"));
        assertTrue(s.contains("token:str"));
        assertTrue(s.contains("openId:str"));
        assertTrue(s.contains("count:num"));
        assertTrue(s.contains("ok:bool"));
        assertFalse("摘要不得泄漏任何值", s.contains("SECRET-123"));
        assertFalse("摘要不得泄漏任何值", s.contains("u999"));
        assertFalse("摘要不得泄漏任何值", s.contains("\"a\""));
    }

    @Test
    public void redactMasksSensitiveJsonValues() {
        String raw = "{\"token\":\"SECRET-123\",\"open_id\":\"u999\",\"name\":\"礼包\"}";
        String s = ResponseBrief.redact(raw);
        assertFalse(s.contains("SECRET-123"));
        assertFalse(s.contains("u999"));
        assertTrue(s.contains("\"name\":\"礼包\""));
        assertTrue(s.contains("***"));
    }

    @Test
    public void redactMasksFormQueryValues() {
        String raw = "code=200&access_token=abc123&openid=u999&vendor=xwz";
        String s = ResponseBrief.redact(raw);
        assertFalse(s.contains("abc123"));
        assertFalse(s.contains("u999"));
        assertTrue(s.contains("code=200"));
        assertTrue(s.contains("vendor=xwz"));
    }

    @Test
    public void briefTruncatesLongResponse() {
        String raw = "{\"msg\":\"" + repeat('a', 500) + "\"}";
        String s = ResponseBrief.brief(raw, 80);
        assertFalse("应被截断", s.length() > 120);
        assertTrue(s.contains("len="));
    }

    @Test
    public void malformedInputIsSafe() {
        assertEquals("<empty>", ResponseBrief.summarize(null));
        assertEquals("<empty>", ResponseBrief.summarize("   "));
        assertEquals("<non-json len=8>", ResponseBrief.summarize("not-json"));
        assertEquals("", ResponseBrief.redact(null));
        assertEquals("", ResponseBrief.brief(null));
    }

    private static String repeat(char c, int n) {
        StringBuilder sb = new StringBuilder(n);
        for (int i = 0; i < n; i++) {
            sb.append(c);
        }
        return sb.toString();
    }
}
