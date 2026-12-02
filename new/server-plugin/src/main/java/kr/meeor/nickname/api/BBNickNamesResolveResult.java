package kr.meeor.nickname.api;

import java.util.List;

public record BBNickNamesResolveResult(
        Status status,
        List<NicknamePlayerView> matches
) {
    public BBNickNamesResolveResult {
        matches = List.copyOf(matches);
    }

    public enum Status {
        FOUND,
        NOT_FOUND,
        AMBIGUOUS
    }
}
