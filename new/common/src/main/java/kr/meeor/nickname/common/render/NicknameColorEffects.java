package kr.meeor.nickname.common.render;

import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.sync.NicknameLineMode;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.TextSegment;

import java.util.ArrayList;
import java.util.List;

public final class NicknameColorEffects {
    private static final float RAINBOW_SPACING = 0.08F;
    private static final long RAINBOW_PERIOD_MS = 4200L;
    private static final long GRADIENT_PERIOD_MS = 3200L;
    private static final List<Integer> TAB_RAINBOW_PALETTE = List.of(0xFF0000, 0xFFAA00);

    private NicknameColorEffects() {
    }

    public static NicknameLine apply(NicknameLine line, NicknameRenderState state, int lineIndex, int lineCount, long frameMillis) {
        if (lineIndex >= 0 && lineIndex < state.nicknameLineModes().size()) {
            NicknameLineMode mode = state.nicknameLineModes().get(lineIndex);
            return apply(line, mode.colorMode(), mode.animationMode(), "all", state.defaultColorRgb(), state.gradientColorsRgb(), lineIndex, lineCount, frameMillis);
        }
        return apply(line, state.colorMode(), state.animationMode(), state.nicknameLineSelector(), state.defaultColorRgb(), state.gradientColorsRgb(), lineIndex, lineCount, frameMillis);
    }

    public static NicknameLine applyPrefix(NicknameLine line, NicknameRenderState state, int lineIndex, int lineCount, long frameMillis) {
        if (lineIndex >= 0 && lineIndex < state.prefixLineModes().size()) {
            NicknameLineMode mode = state.prefixLineModes().get(lineIndex);
            return apply(line, mode.colorMode(), mode.animationMode(), "all", state.prefixDefaultColorRgb(), state.prefixGradientColorsRgb(), lineIndex, lineCount, frameMillis);
        }
        return apply(line, state.prefixColorMode(), state.prefixAnimationMode(), state.prefixLineSelector(), state.prefixDefaultColorRgb(), state.prefixGradientColorsRgb(), lineIndex, lineCount, frameMillis);
    }

    public static NicknameLine applyStatus(NicknameLine line) {
        return line;
    }

    public static NicknameLine applyTab(NicknameLine line, NicknameRenderState state, int lineIndex, int lineCount) {
        if (lineIndex >= 0 && lineIndex < state.nicknameLineModes().size()) {
            NicknameLineMode mode = state.nicknameLineModes().get(lineIndex);
            return applyTab(line, mode.colorMode(), mode.animationMode(), state.defaultColorRgb(), state.gradientColorsRgb(), lineIndex, lineCount);
        }
        if (!inScope(state.nicknameLineSelector(), lineIndex + 1)) {
            return line;
        }
        return applyTab(line, state.colorMode(), state.animationMode(), state.defaultColorRgb(), state.gradientColorsRgb(), lineIndex, lineCount);
    }

    public static NicknameLine applyPrefixTab(NicknameLine line, NicknameRenderState state, int lineIndex, int lineCount) {
        if (lineIndex >= 0 && lineIndex < state.prefixLineModes().size()) {
            NicknameLineMode mode = state.prefixLineModes().get(lineIndex);
            return applyTab(line, mode.colorMode(), mode.animationMode(), state.prefixDefaultColorRgb(), state.prefixGradientColorsRgb(), lineIndex, lineCount);
        }
        if (!inScope(state.prefixLineSelector(), lineIndex + 1)) {
            return line;
        }
        return applyTab(line, state.prefixColorMode(), state.prefixAnimationMode(), state.prefixDefaultColorRgb(), state.prefixGradientColorsRgb(), lineIndex, lineCount);
    }

    private static NicknameLine applyTab(
            NicknameLine line,
            NicknameColorMode colorMode,
            NicknameAnimationMode animationMode,
            int defaultColorRgb,
            List<Integer> gradientColorsRgb,
            int lineIndex,
            int lineCount
    ) {
        if (line == null || line.segments().isEmpty()) {
            return line;
        }
        if (animationMode == NicknameAnimationMode.RAINBOW || colorMode == NicknameColorMode.RAINBOW) {
            return gradient(line, TAB_RAINBOW_PALETTE, false, 0L, lineIndex, lineCount);
        }
        if (animationMode == NicknameAnimationMode.GRADIENT_SCROLL || colorMode == NicknameColorMode.ANIMATED_GRADIENT) {
            return gradient(line, gradientPalette(defaultColorRgb, gradientColorsRgb), false, 0L, lineIndex, lineCount);
        }
        return switch (colorMode) {
            case NONE -> line;
            case STATIC -> tint(line, defaultColorRgb);
            case GRADIENT -> gradient(line, gradientPalette(defaultColorRgb, gradientColorsRgb), false, 0L, lineIndex, lineCount);
            case RAINBOW, ANIMATED_GRADIENT -> throw new IllegalStateException("Animated tab modes must be handled before the switch");
        };
    }

    private static NicknameLine apply(
            NicknameLine line,
            NicknameColorMode colorMode,
            NicknameAnimationMode animationMode,
            String lineSelector,
            int defaultColorRgb,
            List<Integer> gradientColorsRgb,
            int lineIndex,
            int lineCount,
            long frameMillis
    ) {
        if (line == null || line.segments().isEmpty()) {
            return line;
        }
        if (!inScope(lineSelector, lineIndex + 1)) {
            return line;
        }

        if (animationMode == NicknameAnimationMode.RAINBOW) {
            return rainbow(line, frameMillis, lineIndex);
        }
        if (animationMode == NicknameAnimationMode.GRADIENT_SCROLL) {
            return gradient(line, gradientPalette(defaultColorRgb, gradientColorsRgb), true, frameMillis, lineIndex, lineCount);
        }

        return switch (colorMode) {
            case NONE -> line;
            case STATIC -> tint(line, defaultColorRgb);
            case GRADIENT -> gradient(line, gradientPalette(defaultColorRgb, gradientColorsRgb), false, frameMillis, lineIndex, lineCount);
            case RAINBOW -> rainbow(line, frameMillis, lineIndex);
            case ANIMATED_GRADIENT -> gradient(line, gradientPalette(defaultColorRgb, gradientColorsRgb), true, frameMillis, lineIndex, lineCount);
        };
    }

    private static NicknameLine rainbow(NicknameLine line, long frameMillis, int lineIndex) {
        int visibleIndex = 0;
        List<TextSegment> segments = new ArrayList<>();
        float phase = phase(frameMillis, RAINBOW_PERIOD_MS) - lineIndex * 0.11F;
        for (TextSegment segment : line.segments()) {
            String text = segment.text();
            for (int offset = 0; offset < text.length(); ) {
                int codePoint = text.codePointAt(offset);
                int charLength = Character.charCount(codePoint);
                String glyph = text.substring(offset, offset + charLength);
                int rgb = Character.isWhitespace(codePoint)
                        ? segment.rgb()
                        : hsbToRgb((visibleIndex * RAINBOW_SPACING - phase) % 1.0F, 0.85F, 1.0F);
                segments.add(new TextSegment(glyph, rgb, segment.decoration()));
                if (!Character.isWhitespace(codePoint)) {
                    visibleIndex++;
                }
                offset += charLength;
            }
        }
        return new NicknameLine(segments);
    }

    private static NicknameLine gradient(NicknameLine line, List<Integer> palette, boolean animated, long frameMillis, int lineIndex, int lineCount) {
        int visibleCount = visibleGlyphCount(line);
        if (visibleCount <= 1) {
            return tint(line, palette.get(0));
        }

        int visibleIndex = 0;
        List<TextSegment> segments = new ArrayList<>();
        double scroll = animated ? phase(frameMillis, GRADIENT_PERIOD_MS) + lineIndex / Math.max(1.0D, lineCount) : 0.0D;
        for (TextSegment segment : line.segments()) {
            String text = segment.text();
            for (int offset = 0; offset < text.length(); ) {
                int codePoint = text.codePointAt(offset);
                int charLength = Character.charCount(codePoint);
                String glyph = text.substring(offset, offset + charLength);
                int rgb = segment.rgb();
                if (!Character.isWhitespace(codePoint)) {
                    double progress = visibleIndex / (double) (visibleCount - 1);
                    if (animated) {
                        progress = wave(progress - scroll);
                    }
                    rgb = gradientColor(palette, progress);
                    visibleIndex++;
                }
                segments.add(new TextSegment(glyph, rgb, segment.decoration()));
                offset += charLength;
            }
        }
        return new NicknameLine(segments);
    }

    private static boolean inScope(String selector, int oneBasedLineIndex) {
        if (selector == null || selector.isBlank() || "all".equalsIgnoreCase(selector)) {
            return true;
        }
        String normalized = selector.replace(" ", "").toLowerCase(java.util.Locale.ROOT);
        for (String part : normalized.split(",")) {
            if (part.isBlank()) {
                continue;
            }
            int rangeIndex = part.indexOf("..");
            if (rangeIndex > 0) {
                Integer start = parsePositiveInt(part.substring(0, rangeIndex));
                Integer end = parsePositiveInt(part.substring(rangeIndex + 2));
                if (start != null && end != null && oneBasedLineIndex >= Math.min(start, end) && oneBasedLineIndex <= Math.max(start, end)) {
                    return true;
                }
                continue;
            }
            Integer line = parsePositiveInt(part);
            if (line != null && line == oneBasedLineIndex) {
                return true;
            }
        }
        return false;
    }

    private static Integer parsePositiveInt(String raw) {
        try {
            int value = Integer.parseInt(raw);
            return value > 0 ? value : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static List<Integer> gradientPalette(int defaultColorRgb, List<Integer> colors) {
        if (colors.size() >= 2) {
            return colors;
        }
        return List.of(defaultColorRgb, 0x55FFFF);
    }

    private static int gradientColor(List<Integer> palette, double progress) {
        if (palette.size() == 1) {
            return palette.get(0);
        }
        double clamped = Math.max(0.0D, Math.min(1.0D, progress));
        double scaled = clamped * (palette.size() - 1);
        int index = (int) Math.floor(scaled);
        if (index >= palette.size() - 1) {
            return palette.get(palette.size() - 1);
        }
        return lerpColor(palette.get(index), palette.get(index + 1), scaled - index);
    }

    private static NicknameLine tint(NicknameLine line, int rgb) {
        List<TextSegment> segments = new ArrayList<>(line.segments().size());
        for (TextSegment segment : line.segments()) {
            segments.add(new TextSegment(segment.text(), rgb, segment.decoration()));
        }
        return new NicknameLine(segments);
    }

    private static int visibleGlyphCount(NicknameLine line) {
        int count = 0;
        for (TextSegment segment : line.segments()) {
            String text = segment.text();
            for (int offset = 0; offset < text.length(); ) {
                int codePoint = text.codePointAt(offset);
                if (!Character.isWhitespace(codePoint)) {
                    count++;
                }
                offset += Character.charCount(codePoint);
            }
        }
        return count;
    }

    private static double wave(double value) {
        double wrapped = value - Math.floor(value);
        return wrapped <= 0.5D ? wrapped * 2.0D : (1.0D - wrapped) * 2.0D;
    }

    private static float phase(long frameMillis, long periodMillis) {
        long period = Math.max(1L, periodMillis);
        return (frameMillis % period) / (float) period;
    }

    private static int lerpColor(int startRgb, int endRgb, double progress) {
        double clamped = Math.max(0.0D, Math.min(1.0D, progress));
        int sr = (startRgb >> 16) & 0xFF;
        int sg = (startRgb >> 8) & 0xFF;
        int sb = startRgb & 0xFF;
        int er = (endRgb >> 16) & 0xFF;
        int eg = (endRgb >> 8) & 0xFF;
        int eb = endRgb & 0xFF;
        int r = (int) Math.round(sr + (er - sr) * clamped);
        int g = (int) Math.round(sg + (eg - sg) * clamped);
        int b = (int) Math.round(sb + (eb - sb) * clamped);
        return (r << 16) | (g << 8) | b;
    }

    private static int hsbToRgb(float hue, float saturation, float brightness) {
        return java.awt.Color.HSBtoRGB(hue < 0.0F ? hue + 1.0F : hue, saturation, brightness) & 0xFFFFFF;
    }
}
