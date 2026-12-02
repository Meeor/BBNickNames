package kr.meeor.nickname.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import kr.meeor.nickname.client.access.BBNicknameAvatarRenderState;
import kr.meeor.nickname.client.config.NicknameRenderConfig;
import kr.meeor.nickname.client.network.NicknameClientNetwork;
import kr.meeor.nickname.client.render.NicknameComponentFactory;
import kr.meeor.nickname.client.render.NicknameLineLayout;
import kr.meeor.nickname.client.render.NicknameVisibility;
import kr.meeor.nickname.common.sync.NicknameRenderState;
import kr.meeor.nickname.common.text.NicknameLine;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.state.@cameraStatePrefix@CameraRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.UUID;

@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererMixin {
    @Unique
    private static final NicknameRenderConfig BBNICKNAMES_RENDER_CONFIG = NicknameRenderConfig.defaults();

    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V", at = @At("TAIL"))
    private void bbnicknames$extractOwnerUuid(Avatar avatar, AvatarRenderState state, float partialTick, CallbackInfo ci) {
        BBNicknameAvatarRenderState nicknameState = (BBNicknameAvatarRenderState) state;
        nicknameState.bbnicknames$setOwnerUuid(avatar.getUUID());
        nicknameState.bbnicknames$setPlayerAvatar(avatar instanceof Player);
    }

    @Inject(method = "@avatarNameMethod@(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;Lnet/minecraft/client/renderer/state/@cameraStateDescriptor@CameraRenderState;)V", at = @At("HEAD"), cancellable = true)
    private void bbnicknames$submitNicknameTag(AvatarRenderState avatar, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
        BBNicknameAvatarRenderState nicknameState = (BBNicknameAvatarRenderState) avatar;
        if (!nicknameState.bbnicknames$isPlayerAvatar()) {
            return;
        }

        ci.cancel();
        UUID ownerUuid = nicknameState.bbnicknames$ownerUuid();
        NicknameRenderState state = ownerUuid == null ? null : NicknameClientNetwork.state().renderState(ownerUuid);
        if (!NicknameVisibility.shouldRender(BBNICKNAMES_RENDER_CONFIG, avatar.isInvisible, avatar.isSpectator, state)) {
            return;
        }

        List<NicknameLine> lines = NicknameLineLayout.visibleLines(state, System.currentTimeMillis());
        double verticalOffset = BBNICKNAMES_RENDER_CONFIG.verticalOffset();
        Vec3 attachment = avatar.nameTagAttachment == null
                ? new Vec3(0.0D, avatar.boundingBoxHeight + verticalOffset, 0.0D)
                : avatar.nameTagAttachment.add(0.0D, verticalOffset, 0.0D);
        for (int index = 0; index < lines.size(); index++) {
            collector.submitNameTag(
                    pose, attachment, NicknameLineLayout.yOffsetFor(index, lines.size()),
                    NicknameComponentFactory.toComponent(lines.get(index)), !avatar.isDiscrete, avatar.lightCoords,
                    @nameTagDistance@camera
            );
        }
    }
}
