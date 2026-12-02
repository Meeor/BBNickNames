package kr.meeor.nickname.server.display;

import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;

import java.util.List;

public final class NicknameComponentFactory {
    private NicknameComponentFactory() {
    }

    public static Component joinLines(List<NicknameLine> lines, String separator, String fallbackName) {
        if (lines == null || lines.isEmpty()) {
            return Component.text(fallbackName, NamedTextColor.WHITE);
        }

        TextComponent.Builder builder = Component.text();
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                builder.append(Component.text(" ", NamedTextColor.WHITE));
            }
            builder.append(toComponent(lines.get(i)));
        }
        return builder.build();
    }

    public static Component displayName(
            List<NicknameLine> prefixLines,
            List<NicknameLine> nicknameLines,
            List<NicknameLine> statusLines,
            String separator,
            String fallbackName
    ) {
        TextComponent.Builder builder = Component.text();
        boolean appended = appendSection(builder, prefixLines, separator, false);
        appended = appendSection(builder, nicknameLines, separator, appended);
        appendSection(builder, statusLines, separator, appended);
        Component component = builder.build();
        if (!component.children().isEmpty()) {
            return component;
        }
        return Component.text(fallbackName, NamedTextColor.WHITE);
    }

    private static Component toComponent(NicknameLine line) {
        TextComponent.Builder builder = Component.text();
        for (TextSegment segment : line.segments()) {
            builder.append(toComponent(segment));
        }
        return builder.build();
    }

    private static boolean appendSection(TextComponent.Builder builder, List<NicknameLine> lines, String sectionSeparator, boolean alreadyAppended) {
        if (lines == null || lines.isEmpty()) {
            return alreadyAppended;
        }
        String effectiveSectionSeparator = sectionSeparator == null ? " " : sectionSeparator;
        boolean appended = alreadyAppended;
        for (int i = 0; i < lines.size(); i++) {
            if (appended) {
                String separator = i == 0 && alreadyAppended ? effectiveSectionSeparator : " ";
                builder.append(Component.text(separator, NamedTextColor.WHITE));
            }
            builder.append(toComponent(lines.get(i)));
            appended = true;
        }
        return appended;
    }

    private static Component toComponent(TextSegment segment) {
        TextDecorationState decoration = segment.decoration();
        return Component.text(segment.text(), TextColor.color(segment.rgb()))
                .decoration(TextDecoration.BOLD, decoration.bold())
                .decoration(TextDecoration.ITALIC, decoration.italic())
                .decoration(TextDecoration.UNDERLINED, decoration.underlined())
                .decoration(TextDecoration.STRIKETHROUGH, decoration.strikethrough())
                .decoration(TextDecoration.OBFUSCATED, decoration.obfuscated());
    }
}
