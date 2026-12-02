package kr.meeor.nickname.fabric.server;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

final class FabricPayloadRegistry {
    private FabricPayloadRegistry() {}

    static void register() {
        PayloadTypeRegistry.serverboundPlay().register(FabricNicknamePayload.TYPE, FabricNicknamePayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FabricNicknamePayload.TYPE, FabricNicknamePayload.CODEC);
    }
}
