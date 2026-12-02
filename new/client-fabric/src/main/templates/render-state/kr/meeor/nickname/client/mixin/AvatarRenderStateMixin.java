package kr.meeor.nickname.client.mixin;

import kr.meeor.nickname.client.access.BBNicknameAvatarRenderState;
import net.minecraft.client.renderer.entity.state.@renderStateClass@;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import java.util.UUID;

@Mixin(@renderStateClass@.class)
public abstract class AvatarRenderStateMixin implements BBNicknameAvatarRenderState {
    @Unique
    private UUID bbnicknames$ownerUuid;

    @Unique
    private boolean bbnicknames$playerAvatar;

    @Override
    public void bbnicknames$setOwnerUuid(UUID ownerUuid) {
        this.bbnicknames$ownerUuid = ownerUuid;
    }

    @Override
    public UUID bbnicknames$ownerUuid() {
        return bbnicknames$ownerUuid;
    }

    @Override
    public void bbnicknames$setPlayerAvatar(boolean playerAvatar) {
        this.bbnicknames$playerAvatar = playerAvatar;
    }

    @Override
    public boolean bbnicknames$isPlayerAvatar() {
        return bbnicknames$playerAvatar;
    }
}
