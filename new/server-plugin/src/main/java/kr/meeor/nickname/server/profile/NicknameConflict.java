package kr.meeor.nickname.server.profile;

import java.util.UUID;

public record NicknameConflict(Type type, UUID ownerUuid, String displayName) {
    public enum Type {
        NICKNAME,
        MINECRAFT_NAME
    }
}
