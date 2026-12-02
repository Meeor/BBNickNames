package kr.meeor.nickname.common.text;

public final class NicknameRawText {
    private NicknameRawText() {
    }

    public static String visibleText(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }

        raw = decodeUnicodeEscapes(raw);

        StringBuilder visible = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char current = raw.charAt(i);
            if (current == '\\' && i + 1 < raw.length() && raw.charAt(i + 1) == 'n') {
                visible.append(' ');
                i++;
                continue;
            }
            if ((current == '&' || current == '§') && i + 1 < raw.length()) {
                char next = raw.charAt(i + 1);
                if (current == '&' && next == '#' && i + 7 < raw.length() && isHex(raw, i + 2, i + 8)) {
                    i += 7;
                    continue;
                }
                if (isLegacyColorChar(next)) {
                    i++;
                    continue;
                }
            }
            if (current == '#' && i + 6 < raw.length() && isHex(raw, i + 1, i + 7)) {
                i += 6;
                continue;
            }
            if (current == '\n' || current == '\r') {
                visible.append(' ');
                continue;
            }
            visible.append(current);
        }
        return visible.toString().trim().replaceAll("\\s+", " ");
    }

    public static String flattenNewlines(String raw) {
        if (raw == null || raw.isEmpty()) {
            return raw == null ? "" : raw;
        }
        return raw.replace("\\n", " ").replace('\n', ' ').replace('\r', ' ');
    }

    public static String decodeUnicodeEscapes(String raw) {
        if (raw == null || raw.indexOf('\\') < 0) {
            return raw;
        }

        StringBuilder decoded = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            if (raw.charAt(i) == '\\'
                    && i + 5 < raw.length()
                    && (raw.charAt(i + 1) == 'u' || raw.charAt(i + 1) == 'U')
                    && isHex(raw, i + 2, i + 6)) {
                decoded.append((char) Integer.parseInt(raw.substring(i + 2, i + 6), 16));
                i += 5;
                continue;
            }
            decoded.append(raw.charAt(i));
        }
        return decoded.toString();
    }

    private static boolean isLegacyColorChar(char value) {
        char lower = Character.toLowerCase(value);
        return (lower >= '0' && lower <= '9') || (lower >= 'a' && lower <= 'f') || (lower >= 'k' && lower <= 'o') || lower == 'r';
    }

    private static boolean isHex(String value, int startInclusive, int endExclusive) {
        for (int i = startInclusive; i < endExclusive; i++) {
            char c = value.charAt(i);
            boolean digit = c >= '0' && c <= '9';
            boolean lower = c >= 'a' && c <= 'f';
            boolean upper = c >= 'A' && c <= 'F';
            if (!digit && !lower && !upper) {
                return false;
            }
        }
        return true;
    }
}
