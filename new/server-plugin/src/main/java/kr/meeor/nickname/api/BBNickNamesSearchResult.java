package kr.meeor.nickname.api;

import java.util.UUID;

public record BBNickNamesSearchResult(
        UUID ownerUuid,
        String minecraftName,
        String nicknameRaw
) {
}
