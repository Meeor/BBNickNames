package kr.meeor.nickname.common.text;

public final class CompletionNormalizer {
    private CompletionNormalizer() {
    }

    public static String normalize(String raw) {
        return NicknameRawText.visibleText(raw).replaceAll("\\s+", "");
    }

    public static String quoteForCommand(String raw) {
        String visible = NicknameRawText.visibleText(raw);
        if (visible.isBlank()) {
            return "";
        }
        if (visible.chars().anyMatch(Character::isWhitespace)) {
            return "\"" + visible.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
        }
        return visible;
    }
}
