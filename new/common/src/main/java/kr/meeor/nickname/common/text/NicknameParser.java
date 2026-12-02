package kr.meeor.nickname.common.text;

import kr.meeor.nickname.common.validation.NicknameValidationResult;

import java.util.ArrayList;
import java.util.List;

public final class NicknameParser {
    private static final int[] LEGACY_COLORS = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA,
            0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF,
            0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private NicknameParser() {
    }

    public static ParseResult parse(String raw, NicknameTextPolicy policy) {
        NicknameTextPolicy effectivePolicy = policy == null ? NicknameTextPolicy.defaults() : policy;
        String decodedRaw = NicknameRawText.decodeUnicodeEscapes(raw);
        if (decodedRaw == null || decodedRaw.isEmpty()) {
            return ParseResult.error("nickname.empty");
        }
        if (decodedRaw.indexOf('\n') >= 0 || decodedRaw.indexOf('\r') >= 0) {
            return ParseResult.error("nickname.physical_newline_disallowed");
        }
        if (!effectivePolicy.allowSectionSign() && decodedRaw.indexOf('§') >= 0) {
            return ParseResult.error("nickname.section_sign_disallowed");
        }

        List<MutableLine> mutableLines = parseSegments(decodedRaw, effectivePolicy);
        if (mutableLines == null) {
            return ParseResult.error("nickname.invalid_hex");
        }
        if (mutableLines.size() > effectivePolicy.maxLines()) {
            return ParseResult.error("nickname.too_many_lines");
        }

        int visibleLength = 0;
        List<NicknameLine> lines = new ArrayList<>();
        for (MutableLine mutableLine : mutableLines) {
            visibleLength += mutableLine.visibleLength;
            lines.add(new NicknameLine(mutableLine.segments));
        }

        if (visibleLength < effectivePolicy.minVisibleLength()) {
            return ParseResult.error("nickname.too_short");
        }
        if (visibleLength > effectivePolicy.maxVisibleLength()) {
            return ParseResult.error("nickname.too_long");
        }

        return new ParseResult(NicknameValidationResult.ok(), lines);
    }

    public static ParseResult parsePlainDefault(String raw, NicknameTextPolicy policy) {
        return parse(raw, policy);
    }

    private static List<MutableLine> parseSegments(String raw, NicknameTextPolicy policy) {
        List<MutableLine> lines = new ArrayList<>();
        MutableLine currentLine = new MutableLine();
        lines.add(currentLine);

        StringBuilder currentText = new StringBuilder();
        int currentColor = policy.defaultColorRgb();
        TextDecorationState decoration = TextDecorationState.NONE;

        for (int i = 0; i < raw.length(); i++) {
            char current = raw.charAt(i);
            if (current == '\\' && i + 1 < raw.length() && raw.charAt(i + 1) == 'n') {
                flush(currentLine, currentText, currentColor, decoration);
                currentLine = new MutableLine();
                lines.add(currentLine);
                i++;
                continue;
            }
            if (current == '&' && i + 1 < raw.length()) {
                char code = Character.toLowerCase(raw.charAt(i + 1));
                if (code == '#') {
                    if (i + 7 >= raw.length() || !isHex(raw, i + 2, i + 8)) {
                        return null;
                    }
                    flush(currentLine, currentText, currentColor, decoration);
                    currentColor = Integer.parseInt(raw.substring(i + 2, i + 8), 16);
                    i += 7;
                    continue;
                }

                int legacyColor = legacyColor(code);
                if (legacyColor >= 0) {
                    flush(currentLine, currentText, currentColor, decoration);
                    currentColor = legacyColor;
                    i++;
                    continue;
                }

                TextDecorationState nextDecoration = applyDecoration(code, decoration);
                if (!nextDecoration.equals(decoration) || code == 'r') {
                    flush(currentLine, currentText, currentColor, decoration);
                    decoration = nextDecoration;
                    if (code == 'r') {
                        currentColor = policy.defaultColorRgb();
                    }
                    i++;
                    continue;
                }
            }
            if (current == '#' && i + 6 < raw.length() && isHex(raw, i + 1, i + 7)) {
                flush(currentLine, currentText, currentColor, decoration);
                currentColor = Integer.parseInt(raw.substring(i + 1, i + 7), 16);
                i += 6;
                continue;
            }

            currentText.append(current);
            if (Character.isHighSurrogate(current) && i + 1 < raw.length() && Character.isLowSurrogate(raw.charAt(i + 1))) {
                currentText.append(raw.charAt(i + 1));
                i++;
            }
        }

        flush(currentLine, currentText, currentColor, decoration);
        return lines;
    }

    private static void flush(MutableLine line, StringBuilder text, int rgb, TextDecorationState decoration) {
        if (text.isEmpty()) {
            return;
        }
        String value = text.toString();
        line.segments.add(new TextSegment(value, rgb, decoration));
        line.visibleLength += value.codePointCount(0, value.length());
        text.setLength(0);
    }

    private static int legacyColor(char code) {
        int digit = Character.digit(code, 16);
        if (digit >= 0 && digit < LEGACY_COLORS.length) {
            return LEGACY_COLORS[digit];
        }
        return -1;
    }

    private static TextDecorationState applyDecoration(char code, TextDecorationState decoration) {
        return switch (code) {
            case 'k' -> decoration.withObfuscated(true);
            case 'l' -> decoration.withBold(true);
            case 'm' -> decoration.withStrikethrough(true);
            case 'n' -> decoration.withUnderlined(true);
            case 'o' -> decoration.withItalic(true);
            case 'r' -> TextDecorationState.NONE;
            default -> decoration;
        };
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

    public record ParseResult(NicknameValidationResult validation, List<NicknameLine> lines) {
        public ParseResult {
            lines = List.copyOf(lines);
        }

        public static ParseResult error(String errorKey) {
            return new ParseResult(NicknameValidationResult.error(errorKey), List.of());
        }

        public boolean valid() {
            return validation.valid();
        }
    }

    private static final class MutableLine {
        private final List<TextSegment> segments = new ArrayList<>();
        private int visibleLength;
    }
}
