package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import java.io.StringReader;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.fail;

public class SettingImportPolicyTest {

    @Test
    public void acceptsConfigWithTopLevelFieldsMap() {
        assertEquals(SettingImportPolicy.Status.OK,
                SettingImportPolicy.check(" {\n  \"version\": 2,\n  \"modelFieldsMap\": {} \n}"));
    }

    @Test
    public void rejectsEmptyAndNull() {
        assertEquals(SettingImportPolicy.Status.EMPTY, SettingImportPolicy.check((String) null));
        assertEquals(SettingImportPolicy.Status.EMPTY, SettingImportPolicy.check("  \n\t "));
    }

    @Test
    public void rejectsNonObjectRoot() {
        assertEquals(SettingImportPolicy.Status.NOT_OBJECT, SettingImportPolicy.check("[{\"modelFieldsMap\":{}}]"));
        assertEquals(SettingImportPolicy.Status.NOT_OBJECT, SettingImportPolicy.check("\"modelFieldsMap\""));
    }

    @Test
    public void rejectsMissingTopLevelKey() {
        assertEquals(SettingImportPolicy.Status.MISSING_FIELDS_MAP, SettingImportPolicy.check("{\"foo\":1}"));
        assertEquals(SettingImportPolicy.Status.MISSING_FIELDS_MAP,
                SettingImportPolicy.check("{\"nested\":{\"modelFieldsMap\":{}}}"));
        assertEquals(SettingImportPolicy.Status.MISSING_FIELDS_MAP,
                SettingImportPolicy.check("{\"a\":\"modelFieldsMap\",\"b\":\"modelFieldsMap\"}"));
    }

    @Test
    public void ignoresBracesAndEscapedQuotesInsideStrings() {
        String text = "{\"note\":\"a } \\\" modelFieldsMap : { \\\"\",\"modelFieldsMap\":{\"x\":1}}";
        assertEquals(SettingImportPolicy.Status.OK, SettingImportPolicy.check(text));
    }

    @Test
    public void findsKeyAfterNestedObjectsAndArrays() {
        String text = "{\"list\":[{\"a\":\"}\"}],\"obj\":{\"b\":1},\"modelFieldsMap\":{}}";
        assertEquals(SettingImportPolicy.Status.OK, SettingImportPolicy.check(text));
    }

    @Test
    public void rejectsWhenOverSizeLimit() {
        assertEquals(SettingImportPolicy.Status.TOO_LARGE,
                SettingImportPolicy.check("{\"modelFieldsMap\":{}}", 8));
    }

    @Test
    public void readLimitedReturnsFullTextUnderLimit() throws Exception {
        assertEquals("{\"a\":1}", SettingImportPolicy.readLimited(new StringReader("{\"a\":1}"), 64));
        assertEquals("", SettingImportPolicy.readLimited(new StringReader(""), 64));
        assertEquals("", SettingImportPolicy.readLimited(null, 64));
    }

    @Test
    public void readLimitedThrowsWhenOverLimit() throws Exception {
        try {
            SettingImportPolicy.readLimited(new StringReader("0123456789"), 5);
            fail("expected TooLargeException");
        } catch (SettingImportPolicy.TooLargeException expected) {
            // ok
        }
    }
}
