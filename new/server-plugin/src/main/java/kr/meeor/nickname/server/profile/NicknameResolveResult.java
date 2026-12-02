package kr.meeor.nickname.server.profile;

import java.util.List;
import java.util.UUID;

public record NicknameResolveResult(Status status, List<UUID> matches) {
    public NicknameResolveResult {
        matches = List.copyOf(matches);
    }

    public static NicknameResolveResult notFound() {
        return new NicknameResolveResult(Status.NOT_FOUND, List.of());
    }

    public static NicknameResolveResult found(UUID ownerUuid) {
        return new NicknameResolveResult(Status.FOUND, List.of(ownerUuid));
    }

    public static NicknameResolveResult ambiguous(List<UUID> ownerUuids) {
        return new NicknameResolveResult(Status.AMBIGUOUS, ownerUuids);
    }

    public enum Status {
        FOUND,
        NOT_FOUND,
        AMBIGUOUS
    }
}
