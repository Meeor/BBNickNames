package kr.meeor.nickname.common.sync;

import kr.meeor.nickname.common.text.NicknameAnimationMode;
import kr.meeor.nickname.common.text.NicknameColorMode;

public record NicknameLineMode(NicknameColorMode colorMode, NicknameAnimationMode animationMode) {
    public static final NicknameLineMode NONE = new NicknameLineMode(NicknameColorMode.NONE, NicknameAnimationMode.NONE);

    public NicknameLineMode {
        if (colorMode == null) {
            colorMode = NicknameColorMode.NONE;
        }
        if (animationMode == null) {
            animationMode = NicknameAnimationMode.NONE;
        }
    }
}
