package io.github.daqinshihuang.sesame.ui.settings;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class CredentialPolicyTest {

    private static final String TOKEN = "e8d23e67-be3d-4812-92f5-6d7d3b53060b";
    private static final String UUID = "385EB086-93A9-45CE-8D9D-2207F4F96BDC";

    @Test
    public void hostMatch() {
        assertTrue(CredentialPolicy.isHostMatch("https://m.3hours.taobao.com/donateStep", CredentialPolicy.HOST_3HOURS));
        assertTrue(CredentialPolicy.isHostMatch("HTTPS://M.3HOURS.TAOBAO.COM/x", CredentialPolicy.HOST_3HOURS));
        assertFalse(CredentialPolicy.isHostMatch("https://example.com/?next=m.3hours.taobao.com", CredentialPolicy.HOST_3HOURS));
        assertFalse(CredentialPolicy.isHostMatch("ftp://m.3hours.taobao.com/x", CredentialPolicy.HOST_3HOURS));
        assertFalse(CredentialPolicy.isHostMatch(null, CredentialPolicy.HOST_3HOURS));
        assertFalse(CredentialPolicy.isHostMatch("https://m.3hours.taobao.com", ""));
    }

    @Test
    public void headerLookupIsCaseInsensitive() {
        Map<String, String> headers = new HashMap<>();
        headers.put("CSR-TOKEN", TOKEN);
        headers.put("csr-uuid", UUID);
        assertEquals(TOKEN, CredentialPolicy.header(headers, "csr-token"));
        assertEquals(UUID, CredentialPolicy.header(headers, "CSR-UUID"));
        assertNull(CredentialPolicy.header(headers, "missing"));
        assertNull(CredentialPolicy.header(null, "csr-token"));
    }

    @Test
    public void credentialValidation() {
        assertTrue(CredentialPolicy.isValidValue("csr-token", TOKEN));
        assertTrue(CredentialPolicy.isValidValue("csr-uuid", UUID));
        assertFalse(CredentialPolicy.isValidValue("csr-token", "not-a-uuid"));
        assertFalse(CredentialPolicy.isValidValue("csr-token", ""));
        assertFalse(CredentialPolicy.isValidValue("csr-token", null));
        assertFalse(CredentialPolicy.isValidValue("x-custom", "null"));
        assertFalse(CredentialPolicy.isValidValue("x-custom", "undefined"));
        assertFalse(CredentialPolicy.isValidValue("x-custom", "has space"));
        assertFalse(CredentialPolicy.isValidValue("x-custom", "short"));
        assertTrue(CredentialPolicy.isValidValue("x-custom", "abcdefgh1234"));
        assertTrue(CredentialPolicy.isValidPair(TOKEN, UUID));
        assertFalse(CredentialPolicy.isValidPair(TOKEN, TOKEN));
    }

    @Test
    public void maskDoesNotLeakFullValue() {
        String masked = CredentialPolicy.mask(TOKEN);
        assertFalse(masked.contains(TOKEN));
        assertTrue(masked.startsWith("e8d2..."));
        assertTrue(masked.contains("(len=36)"));
        assertEquals("(空)", CredentialPolicy.mask(null));
        assertEquals("***(len=4)", CredentialPolicy.mask("abcd"));
    }

    @Test
    public void freshnessAndPromptDedup() {
        long now = 1_000_000_000_000L;
        assertFalse(CredentialPolicy.isFresh(0L, now));
        assertTrue(CredentialPolicy.isFresh(now - 1000L, now));
        assertFalse(CredentialPolicy.isFresh(now - CredentialPolicy.FRESH_WINDOW_MS - 1, now));
        assertTrue(CredentialPolicy.alreadyPromptedToday("2026-12-24", "2026-12-24"));
        assertFalse(CredentialPolicy.alreadyPromptedToday("2026-12-24", "2026-12-23"));
        assertFalse(CredentialPolicy.alreadyPromptedToday("2026-12-24", null));
    }

    @Test
    public void logTexts() {
        String ok = CredentialPolicy.updatedText("3小时公益", "CRVRequestProxy", TOKEN, UUID, true);
        assertTrue(ok.contains("CRVRequestProxy"));
        assertTrue(ok.contains("已落盘"));
        assertFalse(ok.contains(TOKEN));
        assertTrue(CredentialPolicy.updatedText("3小时公益", "loadUrl", TOKEN, UUID, false).contains("落盘失败"));
        assertTrue(CredentialPolicy.expiredText("3小时公益").contains("凭证失效"));
        assertTrue(CredentialPolicy.failedSaveText("3小时公益").contains("写盘失败"));
        assertTrue(CredentialPolicy.restoredText("3小时公益").contains("已恢复有效"));
    }
}
