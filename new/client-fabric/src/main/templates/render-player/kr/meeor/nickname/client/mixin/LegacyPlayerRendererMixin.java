package kr.meeor.nickname.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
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
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(PlayerRenderer.class)
public abstract class LegacyPlayerRendererMixin extends LivingEntityRenderer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    @Unique
    private static final NicknameRenderConfig BBNICKNAMES_RENDER_CONFIG = NicknameRenderConfig.defaults();

    protected LegacyPlayerRendererMixin(EntityRendererProvider.Context context, PlayerModel<AbstractClientPlayer> model, float shadowRadius) {
        super(context, model, shadowRadius);
    }

    @Inject(method = "renderNameTag(Lnet/minecraft/client/player/AbstractClientPlayer;Lnet/minecraft/network/chat/Component;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I@legacyNameDescriptor@)V", at = @At("HEAD"), cancellable = true)
    private void bbnicknames$renderNickname(AbstractClientPlayer player, Component name, PoseStack pose, MultiBufferSource buffers, int light@legacyNameArgument@, CallbackInfo ci) {
        ci.cancel();
        NicknameRenderState state = NicknameClientNetwork.state().renderState(player.getUUID());
        if (!NicknameVisibility.shouldRender(BBNICKNAMES_RENDER_CONFIG, player.isInvisible(), player.isSpectator(), state)) {
            return;
        }

        List<NicknameLine> lines = NicknameLineLayout.visibleLines(state, System.currentTimeMillis());
        for (int index = 0; index < lines.size(); index++) {
            pose.pushPose();
            try {
                pose.translate(0, BBNICKNAMES_RENDER_CONFIG.verticalOffset() - NicknameLineLayout.yOffsetFor(index, lines.size()) * 0.025D, 0);
                super.renderNameTag(player, NicknameComponentFactory.toComponent(lines.get(index)), pose, buffers, light@legacyNamePass@);
            } finally {
                pose.popPose();
            }
        }
    }
}
