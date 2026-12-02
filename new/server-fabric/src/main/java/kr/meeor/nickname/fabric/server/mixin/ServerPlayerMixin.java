package kr.meeor.nickname.fabric.server.mixin;

import kr.meeor.nickname.fabric.server.FabricNickServer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
    @Inject(method = "getTabListDisplayName", at = @At("RETURN"), cancellable = true)
    private void bbnicknames$displayName(CallbackInfoReturnable<Component> callback) {
        Component nickname = FabricNickServer.displayName((ServerPlayer) (Object) this, true);
        if (nickname != null) {
            callback.setReturnValue(nickname);
        }
    }
}
