package io.github.daqinshihuang.sesame.ui.settings;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SettingTimeCodecTest {

    @Test
    public void parsesCompactFourDigit() {
        assertEquals(8 * 60, SettingTimeCodec.parseMinutes("0800", -1));
        assertEquals(23 * 60 + 59, SettingTimeCodec.parseMinutes("2359", -1));
    }

    @Test
    public void parsesColonFormWithoutCorruptingHour() {
        // 基线把 "8:00" 的数字拼成 "800"，再 take(2)="80" 被 coerce 成 23 点
        assertEquals(8 * 60, SettingTimeCodec.parseMinutes("8:00", -1));
        assertEquals(8 * 60 + 5, SettingTimeCodec.parseMinutes("08:05", -1));
        assertEquals(0, SettingTimeCodec.parseMinutes("0:00", -1));
    }

    @Test
    public void parsesThreeDigitsAsHourPlusTwoDigitMinute() {
        assertEquals(8 * 60, SettingTimeCodec.parseMinutes("800", -1));
        assertEquals(8 * 60 + 5, SettingTimeCodec.parseMinutes("805", -1));
    }

    @Test
    public void parsesHourOnly() {
        assertEquals(8 * 60, SettingTimeCodec.parseMinutes("8", -1));
        assertEquals(23 * 60, SettingTimeCodec.parseMinutes("23", -1));
    }

    @Test
    public void rejectsOutOfRangeInsteadOfCoercing() {
        assertEquals(-1, SettingTimeCodec.parseMinutes("24:00", -1));
        assertEquals(-1, SettingTimeCodec.parseMinutes("23:60", -1));
        assertEquals(-1, SettingTimeCodec.parseMinutes("2400", -1));
        assertEquals(-1, SettingTimeCodec.parseMinutes("12:99", -1));
    }

    @Test
    public void rejectsGarbage() {
        assertEquals(-1, SettingTimeCodec.parseMinutes("abc", -1));
        assertEquals(-1, SettingTimeCodec.parseMinutes("12:3:4", -1));
        assertEquals(-1, SettingTimeCodec.parseMinutes("12345", -1));
        assertFalse(SettingTimeCodec.isValid("12-30"));
    }

    @Test
    public void fallsBackOnEmptyOrNull() {
        assertEquals(455, SettingTimeCodec.parseMinutes(null, 455));
        assertEquals(455, SettingTimeCodec.parseMinutes("   ", 455));
        assertEquals(455, SettingTimeCodec.parseMinutes(":", 455));
    }

    @Test
    public void formatsWithZeroPaddingAndWrapsDay() {
        assertEquals("0805", SettingTimeCodec.format(8 * 60 + 5));
        assertEquals("0000", SettingTimeCodec.format(0));
        assertEquals("0000", SettingTimeCodec.format(-10));
        assertEquals("2359", SettingTimeCodec.format(24 * 60 - 1));
    }

    @Test
    public void acceptsFullWidthColonAndSpaces() {
        assertEquals(8 * 60, SettingTimeCodec.parseMinutes("8：00", -1));
        assertEquals(8 * 60, SettingTimeCodec.parseMinutes(" 08 00 ", -1));
        assertTrue(SettingTimeCodec.isValid("8:00"));
    }
}
