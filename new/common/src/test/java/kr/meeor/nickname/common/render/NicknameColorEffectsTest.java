package kr.meeor.nickname.common.render;

import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameLine;
import kr.meeor.nickname.common.text.TextDecorationState;
import kr.meeor.nickname.common.text.TextSegment;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

class NicknameColorEffectsTest {
    @Test
    void tabRainbowUsesFixedRedToOrangeGradient() {
        NicknameLine result = NicknameColorEffects.applyTab(
                line("AB"),
                state(NicknameColorMode.RAINBOW, NicknameAnimationMode.NONE, List.of()),
                0,
                1
        );

        assertEquals(0xFF0000, result.segments().get(0).rgb());
        assertEquals(0xFFAA00, result.segments().get(1).rgb());
    }

    @Test
    void tabAnimatedGradientUsesConfiguredPaletteWithoutMovement() {
        NicknameRenderState state = state(
                NicknameColorMode.GRADIENT,
                NicknameAnimationMode.GRADIENT_SCROLL,
                List.of(0x112233, 0xAABBCC)
        );

        NicknameLine result = NicknameColorEffects.applyTab(line("AB"), state, 0, 1);

        assertEquals(0x112233, result.segments().get(0).rgb());
        assertEquals(0xAABBCC, result.segments().get(1).rgb());
    }

    @Test
    void chatRainbowSnapshotDependsOnSendTime() {
        NicknameRenderState state = state(NicknameColorMode.RAINBOW, NicknameAnimationMode.NONE, List.of());

        NicknameLine first = NicknameColorEffects.apply(line("AB"), state, 0, 1, 0L);
        NicknameLine second = NicknameColorEffects.apply(line("AB"), state, 0, 1, 2_100L);

        assertNotEquals(first.segments().get(0).rgb(), second.segments().get(0).rgb());
    }

    private static NicknameLine line(String text) {
        return new NicknameLine(List.of(new TextSegment(text, 0xFFFFFF, TextDecorationState.NONE)));
    }

    private static NicknameRenderState state(
            NicknameColorMode colorMode,
            NicknameAnimationMode animationMode,
            List<Integer> palette
    ) {
        return new NicknameRenderState(
                UUID.fromString("00000000-0000-0000-0000-000000000001"),
                "Player",
                true,
                List.of(line("AB")),
                List.of(),
                List.of(),
                colorMode,
                animationMode,
                "all",
                0xFFFFFF,
                palette,
                List.of(),
                NicknameColorMode.NONE,
                NicknameAnimationMode.NONE,
                "all",
                0xFFFFFF,
                List.of(),
                List.of(),
                " ",
                1L
        );
    }
}
