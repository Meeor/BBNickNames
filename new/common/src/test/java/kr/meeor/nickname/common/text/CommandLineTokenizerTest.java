package kr.meeor.nickname.common.text;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandLineTokenizerTest {
    @Test
    void preservesQuotedSpacesAndRemovesQuotes() {
        CommandLineTokenizer.Result result = CommandLineTokenizer.tokenize(new String[]{"set", "Meeor", "\"미오르", "공주\""});
        assertTrue(result.valid());
        assertEquals(List.of("set", "Meeor", "미오르 공주"), result.tokens());
    }

    @Test
    void rejectsUnclosedQuotes() {
        assertFalse(CommandLineTokenizer.tokenize(new String[]{"set", "\"미오르", "공주"}).valid());
    }

    @Test
    void supportsEmptyQuotedValueAndMinimalEscapes() {
        CommandLineTokenizer.Result empty = CommandLineTokenizer.tokenize(new String[]{"set", "\"\""});
        assertEquals(List.of("set", ""), empty.tokens());
        CommandLineTokenizer.Result escaped = CommandLineTokenizer.tokenize(new String[]{"set", "\"a\\\"b\\\\c\""});
        assertEquals(List.of("set", "a\"b\\c"), escaped.tokens());
    }
}
