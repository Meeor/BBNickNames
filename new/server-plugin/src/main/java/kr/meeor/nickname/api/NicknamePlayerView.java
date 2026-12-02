package kr.meeor.nickname.api;

import java.util.UUID;

public record NicknamePlayerView(
        UUID ownerUuid,
        String minecraftName,
        String nicknameRaw,
        String prefixRaw,
        String statusRaw,
        String effectivePrefixRaw,
        String effectiveStatusRaw
) {
}
