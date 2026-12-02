package kr.meeor.nickname.fabric.server;

import kr.meeor.nickname.common.protocol.ModProtocol;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.BiConsumer;

final class FabricPacketTransport {
    private FabricPacketTransport() {}

    static void registerReceiver(BiConsumer<ServerPlayer, byte[]> receiver) {
        ServerPlayNetworking.registerGlobalReceiver(FabricIdentifiers.CHANNEL, (server, player, handler, buffer, responseSender) -> {
            int size = buffer.readableBytes();
            if (size > ModProtocol.HEADER_BYTES + ModProtocol.MAX_PAYLOAD_BYTES) {
                return;
            }
            byte[] data = new byte[size];
            buffer.readBytes(data);
            server.execute(() -> receiver.accept(player, data));
        });
    }

    static boolean canSend(ServerPlayer player) {
        return ServerPlayNetworking.canSend(player, FabricIdentifiers.CHANNEL);
    }

    static void send(ServerPlayer player, byte[] bytes) {
        var buffer = PacketByteBufs.create();
        buffer.writeBytes(bytes);
        ServerPlayNetworking.send(player, FabricIdentifiers.CHANNEL, buffer);
    }
}
