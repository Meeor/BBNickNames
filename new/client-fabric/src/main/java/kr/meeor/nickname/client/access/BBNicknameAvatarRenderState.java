package kr.meeor.nickname.client.access;

import java.util.UUID;

public interface BBNicknameAvatarRenderState {
    void bbnicknames$setOwnerUuid(UUID ownerUuid);

    UUID bbnicknames$ownerUuid();

    void bbnicknames$setPlayerAvatar(boolean playerAvatar);

    boolean bbnicknames$isPlayerAvatar();
}
