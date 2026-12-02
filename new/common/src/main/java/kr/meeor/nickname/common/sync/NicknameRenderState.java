package kr.meeor.nickname.common.sync;

import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;
import kr.meeor.nickname.common.text.NicknameLine;

import java.util.List;
import java.util.UUID;

public record NicknameRenderState(
        UUID ownerUuid,
        String lastKnownMinecraftName,
        boolean overheadEnabled,
        List<NicknameLine> nicknameLines,
        List<NicknameLine> prefixLines,
        List<NicknameLine> statusLines,
        NicknameColorMode colorMode,
        NicknameAnimationMode animationMode,
        String nicknameLineSelector,
        int defaultColorRgb,
        List<Integer> gradientColorsRgb,
        List<NicknameLineMode> nicknameLineModes,
        NicknameColorMode prefixColorMode,
        NicknameAnimationMode prefixAnimationMode,
        String prefixLineSelector,
        int prefixDefaultColorRgb,
        List<Integer> prefixGradientColorsRgb,
        List<NicknameLineMode> prefixLineModes,
        String prefixNicknameSeparator,
        long revision
) {
    public NicknameRenderState {
        if (ownerUuid == null) {
            throw new IllegalArgumentException("ownerUuid cannot be null");
        }
        if (lastKnownMinecraftName == null) {
            lastKnownMinecraftName = "";
        }
        nicknameLines = List.copyOf(nicknameLines);
        prefixLines = List.copyOf(prefixLines);
        statusLines = List.copyOf(statusLines);
        if (colorMode == null) {
            colorMode = NicknameColorMode.NONE;
        }
        if (animationMode == null) {
            animationMode = NicknameAnimationMode.NONE;
        }
        if (nicknameLineSelector == null || nicknameLineSelector.isBlank()) {
            nicknameLineSelector = "all";
        }
        gradientColorsRgb = gradientColorsRgb == null ? List.of() : List.copyOf(gradientColorsRgb);
        nicknameLineModes = nicknameLineModes == null ? List.of() : List.copyOf(nicknameLineModes);
        if (prefixColorMode == null) {
            prefixColorMode = NicknameColorMode.NONE;
        }
        if (prefixAnimationMode == null) {
            prefixAnimationMode = NicknameAnimationMode.NONE;
        }
        if (prefixLineSelector == null || prefixLineSelector.isBlank()) {
            prefixLineSelector = "all";
        }
        prefixGradientColorsRgb = prefixGradientColorsRgb == null ? List.of() : List.copyOf(prefixGradientColorsRgb);
        prefixLineModes = prefixLineModes == null ? List.of() : List.copyOf(prefixLineModes);
        if (prefixNicknameSeparator == null) {
            prefixNicknameSeparator = " ";
        }
    }
}
