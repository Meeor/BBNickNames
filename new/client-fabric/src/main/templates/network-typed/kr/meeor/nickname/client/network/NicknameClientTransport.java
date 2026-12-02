package kr.meeor.nickname.client.network;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

import java.util.function.Consumer;

final class NicknameClientTransport {
    private NicknameClientTransport() {
    }

    static void register(Consumer<byte[]> receiver, Runnable joined, Runnable disconnected) {
        PayloadTypeRegistry.@serverboundPlay@().register(NicknamePayload.TYPE, NicknamePayload.CODEC);
        PayloadTypeRegistry.@clientboundPlay@().register(NicknamePayload.TYPE, NicknamePayload.CODEC);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> joined.run());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> disconnected.run());
        ClientPlayNetworking.registerGlobalReceiver(NicknamePayload.TYPE, (payload, context) -> receiver.accept(payload.bytes()));
    }

    static boolean canSend() {
        return ClientPlayNetworking.canSend(NicknamePayload.TYPE);
    }

    static void send(byte[] payload) {
        ClientPlayNetworking.send(new NicknamePayload(payload));
    }
}
