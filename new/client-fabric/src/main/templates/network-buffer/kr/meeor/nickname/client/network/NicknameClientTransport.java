package kr.meeor.nickname.client.network;

import kr.meeor.nickname.common.protocol.ModProtocol;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

import java.util.function.Consumer;

final class NicknameClientTransport {
    private static final ResourceLocation CHANNEL = ResourceLocation.tryParse(ModProtocol.CHANNEL);

    private NicknameClientTransport() {
    }

    static void register(Consumer<byte[]> receiver, Runnable joined, Runnable disconnected) {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> joined.run());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> disconnected.run());
        ClientPlayNetworking.registerGlobalReceiver(CHANNEL, (client, handler, buffer, sender) -> {
            int length = buffer.readableBytes();
            if (length > ModProtocol.MAX_PAYLOAD_BYTES + ModProtocol.HEADER_BYTES) {
                return;
            }
            byte[] payload = new byte[length];
            buffer.readBytes(payload);
            client.execute(() -> {
                if (client.getConnection() == handler) {
                    receiver.accept(payload);
                }
            });
        });
    }

    static boolean canSend() {
        return ClientPlayNetworking.canSend(CHANNEL);
    }

    static void send(byte[] payload) {
        FriendlyByteBuf buffer = PacketByteBufs.create();
        buffer.writeBytes(payload);
        ClientPlayNetworking.send(CHANNEL, buffer);
    }
}
