package kr.meeor.nickname.common.text;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CompletionNormalizerTest {
    @Test
    void keepsDisplayValueSeparateFromLookupKey() {
        assertEquals("미오르공주", CompletionNormalizer.normalize("&a미오르 공주"));
        assertEquals("\"미오르 공주\"", CompletionNormalizer.quoteForCommand("&a미오르 공주"));
    }
}
