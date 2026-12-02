package kr.meeor.nickname.common.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NicknameRawTextTest {
    @Test
    void flattensEveryNewlineFormToOneSpaceWithoutChangingOtherSpaces() {
        assertEquals("첫째 둘째 셋째 넷째", NicknameRawText.flattenNewlines("첫째\\n둘째\n셋째\r넷째"));
        assertEquals("첫째  둘째", NicknameRawText.flattenNewlines("첫째  둘째"));
    }

    @Test
    void stripsFormattingForCompletionCandidates() {
        assertEquals("테스트 미오르", NicknameRawText.visibleText("&l&#12ABCD테스트&r\\n&n미오르"));
        assertEquals("test", NicknameRawText.visibleText("#00FF00test"));
    }

    @Test
    void keepsPlainUnicodePrivateUseCharacters() {
        assertEquals("\uE001 미오르", NicknameRawText.visibleText("&f\uE001 미오르"));
    }

    @Test
    void decodesUnicodeEscapesAndKeepsMalformedInput() {
        String privateUseEscape = "\\" + "uE001";
        String surrogatePairEscape = "\\" + "uD83D" + "\\" + "uDE00";
        String malformedEscape = "\\" + "uZZZZ";

        assertEquals("\uE001", NicknameRawText.decodeUnicodeEscapes(privateUseEscape));
        assertEquals("😀", NicknameRawText.decodeUnicodeEscapes(surrogatePairEscape));
        assertEquals(malformedEscape, NicknameRawText.decodeUnicodeEscapes(malformedEscape));
    }
}
