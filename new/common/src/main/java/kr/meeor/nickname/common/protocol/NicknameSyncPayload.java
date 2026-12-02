package kr.meeor.nickname.common.protocol;

import kr.meeor.nickname.common.sync.NicknameRenderState;

import java.util.List;

public record NicknameSyncPayload(List<NicknameRenderState> states) {
    public NicknameSyncPayload {
        states = List.copyOf(states);
    }
}
