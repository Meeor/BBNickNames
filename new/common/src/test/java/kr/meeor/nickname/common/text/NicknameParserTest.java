package kr.meeor.nickname.common.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NicknameParserTest {
    @Test
    void defaultNicknameIsWhite() {
        NicknameParser.ParseResult result = NicknameParser.parse("미오르", NicknameTextPolicy.defaults());

        assertTrue(result.valid());
        assertEquals(0xFFFFFF, result.lines().getFirst().segments().getFirst().rgb());
        assertEquals("미오르", result.lines().getFirst().segments().getFirst().text());
    }

    @Test
    void supportsBackslashNOnlyForLineBreak() {
        NicknameParser.ParseResult escaped = NicknameParser.parse("미오\\n르", NicknameTextPolicy.defaults());
        NicknameParser.ParseResult slash = NicknameParser.parse("미오/n르", NicknameTextPolicy.defaults());
        NicknameParser.ParseResult physicalNewline = NicknameParser.parse("미오\n르", NicknameTextPolicy.defaults());

        assertTrue(escaped.valid());
        assertEquals(2, escaped.lines().size());
        assertEquals("미오", escaped.lines().get(0).segments().getFirst().text());
        assertEquals("르", escaped.lines().get(1).segments().getFirst().text());

        assertTrue(slash.valid());
        assertEquals(1, slash.lines().size());
        assertEquals("미오/n르", slash.lines().getFirst().segments().getFirst().text());

        assertFalse(physicalNewline.valid());
        assertEquals("nickname.physical_newline_disallowed", physicalNewline.validation().errorKey());
    }

    @Test
    void supportsHexColor() {
        NicknameParser.ParseResult result = NicknameParser.parse("&#12ABCD미오르", NicknameTextPolicy.defaults());

        assertTrue(result.valid());
        assertEquals(0x12ABCD, result.lines().getFirst().segments().getFirst().rgb());
        assertEquals("미오르", result.lines().getFirst().segments().getFirst().text());
    }

    @Test
    void supportsDirectHexColor() {
        NicknameParser.ParseResult result = NicknameParser.parse("#00FF00test", NicknameTextPolicy.defaults());

        assertTrue(result.valid());
        assertEquals(0x00FF00, result.lines().getFirst().segments().getFirst().rgb());
        assertEquals("test", result.lines().getFirst().segments().getFirst().text());
    }

    @Test
    void parsesUnicodeEscapeAsOneVisibleCharacter() {
        String unicodeEscape = "\\" + "uE001";
        NicknameParser.ParseResult result = NicknameParser.parse(unicodeEscape, NicknameTextPolicy.defaults());

        assertTrue(result.valid());
        assertEquals("\uE001", result.lines().getFirst().segments().getFirst().text());
    }

    @Test
    void decodedPhysicalNewlineCannotBypassValidation() {
        String newlineEscape = "\\" + "u000A";
        NicknameParser.ParseResult result = NicknameParser.parse("미오" + newlineEscape + "르", NicknameTextPolicy.defaults());

        assertFalse(result.valid());
        assertEquals("nickname.physical_newline_disallowed", result.validation().errorKey());
    }

    @Test
    void keepsDecorationWhenColorChanges() {
        NicknameParser.ParseResult result = NicknameParser.parse("&l&c미오&d르", NicknameTextPolicy.defaults());

        assertTrue(result.valid());
        assertEquals(2, result.lines().getFirst().segments().size());
        assertEquals(0xFF5555, result.lines().getFirst().segments().get(0).rgb());
        assertTrue(result.lines().getFirst().segments().get(0).decoration().bold());
        assertEquals(0xFF55FF, result.lines().getFirst().segments().get(1).rgb());
        assertTrue(result.lines().getFirst().segments().get(1).decoration().bold());
    }

    @Test
    void resetClearsColorAndDecoration() {
        NicknameParser.ParseResult result = NicknameParser.parse("&l&c미오&r르", NicknameTextPolicy.defaults());

        assertTrue(result.valid());
        assertEquals(2, result.lines().getFirst().segments().size());
        assertEquals(0xFF5555, result.lines().getFirst().segments().get(0).rgb());
        assertTrue(result.lines().getFirst().segments().get(0).decoration().bold());
        assertEquals(0xFFFFFF, result.lines().getFirst().segments().get(1).rgb());
        assertFalse(result.lines().getFirst().segments().get(1).decoration().bold());
    }

    @Test
    void rejectsSectionSignByDefault() {
        NicknameParser.ParseResult result = NicknameParser.parse("§c미오르", NicknameTextPolicy.defaults());

        assertFalse(result.valid());
        assertEquals("nickname.section_sign_disallowed", result.validation().errorKey());
    }

    @Test
    void rejectsInvalidHexColor() {
        NicknameParser.ParseResult result = NicknameParser.parse("&#12ZZAA미오르", NicknameTextPolicy.defaults());

        assertFalse(result.valid());
        assertEquals("nickname.invalid_hex", result.validation().errorKey());
    }

    @Test
    void rejectsVisibleLengthOverPolicy() {
        NicknameTextPolicy policy = new NicknameTextPolicy(1, 3, 3, false, NicknameTextPolicy.WHITE_RGB);
        NicknameParser.ParseResult result = NicknameParser.parse("&c미오르님", policy);

        assertFalse(result.valid());
        assertEquals("nickname.too_long", result.validation().errorKey());
    }

    @Test
    void rejectsMaxLinesOverPolicy() {
        NicknameTextPolicy policy = new NicknameTextPolicy(1, 32, 2, false, NicknameTextPolicy.WHITE_RGB);
        NicknameParser.ParseResult result = NicknameParser.parse("미\\n오\\n르", policy);

        assertFalse(result.valid());
        assertEquals("nickname.too_many_lines", result.validation().errorKey());
    }
}
