package kr.meeor.nickname.common.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DuplicateKeyNormalizerTest {
    @Test
    void removesColorsWhitespaceAndLineBreaks() {
        assertEquals("미오르", DuplicateKeyNormalizer.normalize("&d미오르"));
        assertEquals("미오르", DuplicateKeyNormalizer.normalize("&#FF88CC미오르"));
        assertEquals("미오르", DuplicateKeyNormalizer.normalize("#FF88CC미오르"));
        assertEquals("미오르", DuplicateKeyNormalizer.normalize("미 오 르"));
        assertEquals("미오르", DuplicateKeyNormalizer.normalize("미오\\n르"));
        assertEquals("미오르", DuplicateKeyNormalizer.normalize("미오\n르"));
    }

    @Test
    void normalizesUnicodeAndCase() {
        assertEquals("abc", DuplicateKeyNormalizer.normalize("Ａ B c"));
    }

    @Test
    void removesControlCharacters() {
        assertEquals("미오르", DuplicateKeyNormalizer.normalize("미\u0000오\t르"));
    }
}
