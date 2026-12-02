package kr.meeor.nickname.fabric.server;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

final class FabricPacketTransport {
    private FabricPacketTransport() {}

    static void registerReceiver(BiConsumer<ServerPlayer, byte[]> receiver) {
        FabricPayloadRegistry.register();
        ServerPlayNetworking.registerGlobalReceiver(FabricNicknamePayload.TYPE,
                (payload, context) -> receiver.accept(context.player(), payload.bytes()));
    }

    static boolean canSend(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, FabricNicknamePayload.TYPE);
    }

    static void send(ServerPlayer player, byte[] bytes) {
        ServerPlayNetworking.send(player, new FabricNicknamePayload(bytes));
    }
}
