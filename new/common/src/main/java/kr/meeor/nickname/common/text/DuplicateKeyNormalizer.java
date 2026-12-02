package kr.meeor.nickname.common.text;

import java.text.Normalizer;
import java.util.Locale;

public final class DuplicateKeyNormalizer {
    private DuplicateKeyNormalizer() {
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return "";
        }

        raw = NicknameRawText.decodeUnicodeEscapes(raw);
        String withoutEscapedNewlines = raw.replace("\\n", "");
        String withoutFormatting = stripLegacyFormatting(withoutEscapedNewlines);
        String normalized = Normalizer.normalize(withoutFormatting, Normalizer.Form.NFKC);
        return normalized
                .replaceAll("\\s+", "")
                .toLowerCase(Locale.ROOT);
    }

    private static String stripLegacyFormatting(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char current = value.charAt(i);
            if ((current == '&' || current == '§') && i + 1 < value.length()) {
                char next = value.charAt(i + 1);
                if (isLegacyCode(next)) {
                    i++;
                    continue;
                }
                if (next == '#' && i + 7 < value.length() && isHex(value, i + 2, i + 8)) {
                    i += 7;
                    continue;
                }
            }
            if (current == '#' && i + 6 < value.length() && isHex(value, i + 1, i + 7)) {
                i += 6;
                continue;
            }
            if (!Character.isISOControl(current)) {
                out.append(current);
            }
        }
        return out.toString();
    }

    private static boolean isLegacyCode(char code) {
        return "0123456789abcdefklmnorABCDEFKLMNOR".indexOf(code) >= 0;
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
