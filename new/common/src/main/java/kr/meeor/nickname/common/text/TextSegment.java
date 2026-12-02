package kr.meeor.nickname.common.text;

public record TextSegment(
        String text,
        int rgb,
        TextDecorationState decoration
) {
    public TextSegment {
        if (text == null) {
            throw new IllegalArgumentException("text cannot be null");
        }
        if (decoration == null) {
            decoration = TextDecorationState.NONE;
        }
    }
}
