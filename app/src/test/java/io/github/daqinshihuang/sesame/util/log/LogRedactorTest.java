package io.github.daqinshihuang.sesame.util.log;

import org.junit.Test;

import java.util.Random;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class LogRedactorTest {

    private static final Pattern LEGACY_PHONE =
            Pattern.compile("(?<!\\d)(1[3-9]\\d)(\\d{4})(\\d{4})(?!\\d)");

    @Test public void phoneMaskingMatchesLegacyRegex() {
        Random random = new Random(42L);
        String[] fixed = {
                "13812345678", "a13812345678b", "138123456789", "013812345678", "13812345678",
                "订单 13812345678 与 15900001111", "12345678901", "12812345678", "19912345678",
                "13:34:10.251", "1234567890", "1381234567", "138123456789 "
        };
        for (String s : fixed) {
            String legacy = LEGACY_PHONE.matcher(s).replaceAll("$1****$3");
            assertEquals(s, legacy, LogRedactor.maskPhones(s));
        }
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < 2000; i++) {
            digits.setLength(0);
            int len = 8 + random.nextInt(7);
            for (int j = 0; j < len; j++) {
                digits.append((char) ('0' + random.nextInt(10)));
            }
            if (random.nextInt(3) == 0) {
                digits.insert(0, 'x');
            }
            String s = digits.toString();
            assertEquals(s, LEGACY_PHONE.matcher(s).replaceAll("$1****$3"), LogRedactor.maskPhones(s));
        }
    }

    @Test public void emailPhoneAndJsonCredentials() {
        assertEquals("138****5678 a***@example.com",
                LogRedactor.mask("13812345678 a@example.com"));
        assertEquals("contact: a***@example.com", LogRedactor.mask("contact: alice@example.com"));
        assertEquals("{\"access_token\":\"***\"}", LogRedactor.mask("{\"access_token\":\"abcdef123\"}"));
        assertEquals("{\"password\":\"***\",\"x\":1}",
                LogRedactor.mask("{\"password\":\"p@ssw0rd\",\"x\":1}"));
        assertEquals("短 token", LogRedactor.mask("短 token"));
        assertEquals("{\"token\":\"***\"}", LogRedactor.mask("{\"token\":\"abcd\"}"));
    }

    @Test public void keyValueAndHeaders() {
        assertFalse(LogRedactor.mask("GET /x?token=abcdef123&a=1").contains("abcdef123"));
        assertTrue(LogRedactor.mask("GET /x?token=abcdef123&a=1").contains("a=1"));
        assertFalse(LogRedactor.mask("password=hunter2 ok").contains("hunter2"));
        assertFalse(LogRedactor.mask("Authorization: Bearer eyJhbGciOiJIUzI1NiJ9.payload").contains("eyJhbGci"));
        assertFalse(LogRedactor.mask("Cookie: sid=abc; uid=123").contains("sid=abc"));
        assertFalse(LogRedactor.mask("set-cookie: a=b; Path=/").contains("a=b"));
        assertFalse(LogRedactor.mask("header Bearer abcdefghijkl").contains("abcdefghijkl"));
        assertEquals("accessToken=***&b=2", LogRedactor.mask("accessToken=abc123&b=2").replace("accessToken", "accessToken"));
    }

    @Test public void longMessagesAreSkipped() {
        String longText = "13812345678 " + "x".repeat(LogRedactor.MAX_MASK_LENGTH);
        assertEquals(longText, LogRedactor.mask(longText));
        assertEquals("x", LogRedactor.mask("x"));
        assertEquals("", LogRedactor.mask(""));
        org.junit.Assert.assertNull(LogRedactor.mask(null));
    }

    @Test public void idempotent() {
        String[] samples = {
                "13812345678 a@b.com token=abc123 Bearer abcdefgh {\"token\":\"abcd\"}",
                "Authorization: Bearer abcdef123 Cookie: sid=xyz; a=b",
                "普通日志 12345678901"
        };
        for (String s : samples) {
            String once = LogRedactor.mask(s);
            assertEquals(once, LogRedactor.mask(once));
        }
    }
}
