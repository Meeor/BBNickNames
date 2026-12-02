package kr.meeor.nickname.fabric.server.mixin;

import kr.meeor.nickname.fabric.server.FabricNickServer;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.PlayerChatMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(PlayerList.class)
abstract class PlayerListMixin {
    @ModifyVariable(
            method = "broadcastChatMessage(Lnet/minecraft/network/chat/PlayerChatMessage;Lnet/minecraft/server/level/ServerPlayer;Lnet/minecraft/network/chat/ChatType$Bound;)V",
            at = @At("HEAD"), argsOnly = true
    )
    private ChatType.Bound bbnicknames$chatName(ChatType.Bound bound, PlayerChatMessage message, ServerPlayer sender, ChatType.Bound original) {
        Component nickname = FabricNickServer.displayName(sender, false);
        return nickname == null ? bound : new ChatType.Bound(bound.chatType(), nickname, bound.targetName());
    }
}
