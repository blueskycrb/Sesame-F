package io.github.daqinshihuang.sesame.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** STEP 8.1 / 8.13：脱敏纯函数测试（JVM 可直接运行，无 Android 依赖）。 */
public class CrashFingerprintTest {

    @Test
    public void masksPhoneNumbers() {
        assertEquals("138****1234", CrashFingerprint.sanitize("13800121234"));
        assertEquals("联系 139****5678 已处理", CrashFingerprint.sanitize("联系 13912345678 已处理"));
    }

    @Test
    public void masksEmails() {
        assertEquals("a***@example.com", CrashFingerprint.sanitize("alice@example.com"));
    }

    @Test
    public void masksCredentialFields() {
        String src = "token=abcdef123456 openid:oXyz987 session=AAA";
        String out = CrashFingerprint.sanitize(src);
        assertEquals(false, out.contains("abcdef123456"));
        assertEquals(false, out.contains("oXyz987"));
        assertEquals(false, out.contains("AAA"));
    }

    @Test
    public void handlesNullAndEmpty() {
        assertEquals("?", CrashFingerprint.sanitize(null));
        assertEquals("?", CrashFingerprint.sanitize(""));
    }
}
