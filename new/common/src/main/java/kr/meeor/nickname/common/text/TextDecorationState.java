package kr.meeor.nickname.common.text;

public record TextDecorationState(
        boolean bold,
        boolean italic,
        boolean underlined,
        boolean strikethrough,
        boolean obfuscated
) {
    public static final TextDecorationState NONE = new TextDecorationState(false, false, false, false, false);

    public TextDecorationState withBold(boolean value) {
        return new TextDecorationState(value, italic, underlined, strikethrough, obfuscated);
    }

    public TextDecorationState withItalic(boolean value) {
        return new TextDecorationState(bold, value, underlined, strikethrough, obfuscated);
    }

    public TextDecorationState withUnderlined(boolean value) {
        return new TextDecorationState(bold, italic, value, strikethrough, obfuscated);
    }

    public TextDecorationState withStrikethrough(boolean value) {
        return new TextDecorationState(bold, italic, underlined, value, obfuscated);
    }

    public TextDecorationState withObfuscated(boolean value) {
        return new TextDecorationState(bold, italic, underlined, strikethrough, value);
    }
}
