package kr.meeor.nickname.fabric.server;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;

final class FabricPayloadRegistry {
    private FabricPayloadRegistry() {}

    static void register() {
        PayloadTypeRegistry.playC2S().register(FabricNicknamePayload.TYPE, FabricNicknamePayload.CODEC);
        PayloadTypeRegistry.playS2C().register(FabricNicknamePayload.TYPE, FabricNicknamePayload.CODEC);
    }
}
