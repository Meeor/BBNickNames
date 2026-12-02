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
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;
import java.util.UUID;

@Mixin(PlayerRenderer.class)
public abstract class PlayerStateRendererMixin extends LivingEntityRenderer<AbstractClientPlayer, PlayerRenderState, PlayerModel> {
    @Unique
    private static final NicknameRenderConfig BBNICKNAMES_RENDER_CONFIG = NicknameRenderConfig.defaults();

    protected PlayerStateRendererMixin(EntityRendererProvider.Context context, PlayerModel model, float shadowRadius) {
        super(context, model, shadowRadius);
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;F)V", at = @At("TAIL"))
    private void bbnicknames$extractOwnerUuid(AbstractClientPlayer player, PlayerRenderState state, float partialTick, CallbackInfo ci) {
        BBNicknameAvatarRenderState nicknameState = (BBNicknameAvatarRenderState) state;
        nicknameState.bbnicknames$setOwnerUuid(player.getUUID());
        nicknameState.bbnicknames$setPlayerAvatar(true);
    }

    @Inject(method = "renderNameTag(Lnet/minecraft/client/renderer/entity/state/PlayerRenderState;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V", at = @At("HEAD"), cancellable = true)
    private void bbnicknames$renderNickname(PlayerRenderState player, Component name, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        ci.cancel();
        UUID ownerUuid = ((BBNicknameAvatarRenderState) player).bbnicknames$ownerUuid();
        NicknameRenderState state = ownerUuid == null ? null : NicknameClientNetwork.state().renderState(ownerUuid);
        if (!NicknameVisibility.shouldRender(BBNICKNAMES_RENDER_CONFIG, player.isInvisible, player.isSpectator, state)) {
            return;
        }

        Vec3 originalAttachment = player.nameTagAttachment;
        if (originalAttachment == null) {
            player.nameTagAttachment = new Vec3(0.0D, player.boundingBoxHeight, 0.0D);
        }
        try {
            List<NicknameLine> lines = NicknameLineLayout.visibleLines(state, System.currentTimeMillis());
            for (int index = 0; index < lines.size(); index++) {
                pose.pushPose();
                try {
                    pose.translate(0, BBNICKNAMES_RENDER_CONFIG.verticalOffset() - NicknameLineLayout.yOffsetFor(index, lines.size()) * 0.025D, 0);
                    super.renderNameTag(player, NicknameComponentFactory.toComponent(lines.get(index)), pose, buffers, light);
                } finally {
                    pose.popPose();
                }
            }
        } finally {
            player.nameTagAttachment = originalAttachment;
        }
    }
}
