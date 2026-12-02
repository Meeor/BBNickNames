package kr.meeor.nickname.client.config;

public record NicknameRenderConfig(
        boolean enabled,
        double verticalOffset,
        int defaultColorRgb,
        boolean selfVisible
) {
    public static NicknameRenderConfig defaults() {
        return new NicknameRenderConfig(true, 0.0D, 0xFFFFFF, false);
    }
}
