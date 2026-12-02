package kr.meeor.nickname.server.profile;

import java.util.UUID;

public record NicknameSearchResult(UUID ownerUuid, String minecraftName, String nicknameRaw) {
}
