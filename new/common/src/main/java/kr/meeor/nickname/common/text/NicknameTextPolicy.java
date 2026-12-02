package kr.meeor.nickname.common.text;

public record NicknameTextPolicy(
        int minVisibleLength,
        int maxVisibleLength,
        int maxLines,
        boolean allowSectionSign,
        int defaultColorRgb
) {
    public static final int WHITE_RGB = 0xFFFFFF;

    public static NicknameTextPolicy defaults() {
        return new NicknameTextPolicy(1, 32, 3, false, WHITE_RGB);
    }
}
