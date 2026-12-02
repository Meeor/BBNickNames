package kr.meeor.nickname.client.render;

import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;

public final class NicknameComponentFactory {
    private NicknameComponentFactory() {
    }

    public static Component toComponent(NicknameLine line) {
        MutableComponent component = Component.empty();
        for (TextSegment segment : line.segments()) {
            component.append(Component.literal(segment.text()).withStyle(style(segment)));
        }
        return component;
    }

    private static Style style(TextSegment segment) {
        TextDecorationState decoration = segment.decoration();
        return Style.EMPTY
                .withColor(segment.rgb())
                .withBold(decoration.bold())
                .withItalic(decoration.italic())
                .withUnderlined(decoration.underlined())
                .withStrikethrough(decoration.strikethrough())
                .withObfuscated(decoration.obfuscated());
    }
}
